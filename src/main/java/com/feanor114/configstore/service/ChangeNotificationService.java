package com.feanor114.configstore.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.feanor114.configstore.model.ChangeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Distributes {@link ChangeEvent}s to:
 * <ol>
 *   <li>SSE subscribers connected to {@code GET /api/events}</li>
 *   <li>Registered webhook URLs via HTTP POST</li>
 * </ol>
 */
@Service
public class ChangeNotificationService {

    private static final Logger log = LoggerFactory.getLogger(ChangeNotificationService.class);

    private final List<SseEmitter>        emitters = new CopyOnWriteArrayList<>();
    private final Set<String>             webhooks = ConcurrentHashMap.newKeySet();
    private final ObjectMapper            mapper   = new ObjectMapper();
    private final HttpClient              http     = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    // ── SSE ────────────────────────────────────────────────────────────────

    /**
     * Creates a new SSE emitter and registers it. The caller is responsible for
     * returning this emitter as the controller response body.
     */
    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(Long.MAX_VALUE);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(()    -> emitters.remove(emitter));
        emitter.onError(e       -> emitters.remove(emitter));
        return emitter;
    }

    // ── Webhooks ───────────────────────────────────────────────────────────

    public boolean registerWebhook(String url) { return webhooks.add(url); }

    public boolean removeWebhook(String url) { return webhooks.remove(url); }

    public Set<String> listWebhooks() { return Set.copyOf(webhooks); }

    // ── Broadcast ─────────────────────────────────────────────────────────

    public void publish(ChangeEvent event) {
        broadcastSse(event);
        dispatchWebhooks(event);
    }

    private void broadcastSse(ChangeEvent event) {
        if (emitters.isEmpty()) return;
        String json = toJson(event);
        emitters.removeIf(emitter -> {
            try {
                emitter.send(SseEmitter.event().data(json));
                return false;
            } catch (IOException | IllegalStateException e) {
                return true; // remove dead emitter
            }
        });
    }

    private void dispatchWebhooks(ChangeEvent event) {
        if (webhooks.isEmpty()) return;
        String json = toJson(event);
        for (String url : webhooks) {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(5))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build();
                http.sendAsync(req, HttpResponse.BodyHandlers.discarding())
                    .exceptionally(ex -> {
                        log.warn("Webhook delivery failed to {}: {}", url, ex.getMessage());
                        return null;
                    });
            } catch (Exception e) {
                log.warn("Failed to dispatch webhook to {}: {}", url, e.getMessage());
            }
        }
    }

    private String toJson(ChangeEvent event) {
        try {
            return mapper.writeValueAsString(Map.of(
                    "type",       event.type().name(),
                    "kind",       event.kind().name(),
                    "key",        event.key(),
                    "payload",    event.payload(),
                    "occurredAt", event.occurredAt().toString()
            ));
        } catch (Exception e) {
            return "{}";
        }
    }
}
