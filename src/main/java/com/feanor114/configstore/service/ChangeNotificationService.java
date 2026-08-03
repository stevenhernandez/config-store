package com.feanor114.configstore.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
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
import java.util.LinkedHashMap;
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
    /**
     * JavaTimeModule is not optional here. Both ConfigEntry and FeatureFlag carry an
     * {@code Instant updatedAt}, and a bare ObjectMapper throws on java.time types
     * rather than serializing them — which the catch in {@link #toJson} then turned
     * into "{}". Between that and the null-payload bug it fixes alongside, every event
     * this service published was an empty object. Boot registers the module on the
     * context's ObjectMapper, but this one is constructed by hand and so misses it.
     */
    private final ObjectMapper            mapper   = new ObjectMapper()
            .registerModule(new JavaTimeModule());
    private final HttpClient              http     = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            // Never follow redirects: a permitted URL that 302s to 169.254.169.254
            // would otherwise walk straight past WebhookUrlPolicy.
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private final WebhookUrlPolicy urlPolicy;

    public ChangeNotificationService(WebhookUrlPolicy urlPolicy) {
        this.urlPolicy = urlPolicy;
    }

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

    /**
     * @throws IllegalArgumentException if the URL is one this service will not call;
     *         see {@link WebhookUrlPolicy}. Rejecting at registration gives the caller
     *         a usable error instead of a webhook that silently never fires.
     */
    public boolean registerWebhook(String url) {
        urlPolicy.check(url);
        return webhooks.add(url);
    }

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
            // Re-checked per delivery, not just at registration: a host that resolved
            // to a public address when it was registered can resolve somewhere else
            // by the time we actually send.
            if (!urlPolicy.isAllowed(url)) continue;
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

    /**
     * DELETED events carry a null payload — there is no entity left to describe. That
     * makes {@link Map#of} the wrong builder here: it throws NPE on null values, and
     * the catch below turned every deletion into a literal "{}", so subscribers were
     * told something changed but never what. LinkedHashMap accepts the null and
     * preserves field order for readability on the wire.
     */
    private String toJson(ChangeEvent event) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("type",       event.type().name());
            body.put("kind",       event.kind().name());
            body.put("key",        event.key());
            body.put("payload",    event.payload());
            body.put("occurredAt", event.occurredAt().toString());
            return mapper.writeValueAsString(body);
        } catch (Exception e) {
            log.warn("Could not serialize change event for {} {}: {}",
                    event.kind(), event.key(), e.getMessage());
            return "{}";
        }
    }
}
