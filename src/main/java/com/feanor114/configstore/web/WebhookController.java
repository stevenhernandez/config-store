package com.feanor114.configstore.web;

import com.feanor114.configstore.service.ChangeNotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;

/**
 * REST API for managing webhook registrations.
 *
 * <pre>
 * GET    /api/webhooks          list registered URLs
 * POST   /api/webhooks          register a new URL
 * DELETE /api/webhooks          deregister a URL
 * </pre>
 *
 * <p>When a config change occurs, the store POSTs a JSON {@code ChangeEvent}
 * to every registered URL.</p>
 */
@RestController
@RequestMapping("/api/webhooks")
public class WebhookController {

    private final ChangeNotificationService notifications;

    public WebhookController(ChangeNotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public Set<String> listWebhooks() {
        return notifications.listWebhooks();
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> registerWebhook(
            @RequestBody Map<String, String> body) {
        String url = body.get("url");
        if (url == null || url.isBlank()) return ResponseEntity.badRequest().build();

        boolean added;
        try {
            added = notifications.registerWebhook(url);
        } catch (IllegalArgumentException e) {
            // The URL is one this service refuses to call. The reason is safe to echo —
            // WebhookUrlPolicy names the rule, not what the host resolved to.
            return ResponseEntity.badRequest()
                    .body(Map.of("url", url, "status", "rejected", "reason", e.getMessage()));
        }

        return added
                ? ResponseEntity.status(201).body(Map.of("url", url, "status", "registered"))
                : ResponseEntity.ok(Map.of("url", url, "status", "already_registered"));
    }

    @DeleteMapping
    public ResponseEntity<Void> removeWebhook(@RequestBody Map<String, String> body) {
        String url = body.get("url");
        if (url == null || url.isBlank()) return ResponseEntity.badRequest().build();
        return notifications.removeWebhook(url)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
