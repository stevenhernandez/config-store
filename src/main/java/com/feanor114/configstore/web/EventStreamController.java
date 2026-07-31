package com.feanor114.configstore.web;

import com.feanor114.configstore.service.ChangeNotificationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Server-Sent Events endpoint.
 *
 * <pre>
 * GET /api/events   subscribe to real-time change events (text/event-stream)
 * </pre>
 *
 * <p>Each event is a JSON object matching the {@code ChangeEvent} shape.
 * The connection lives until the client disconnects or the server restarts.</p>
 */
@RestController
@RequestMapping("/api/events")
public class EventStreamController {

    private final ChangeNotificationService notifications;

    public EventStreamController(ChangeNotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping(produces = "text/event-stream")
    public SseEmitter subscribe() {
        return notifications.subscribe();
    }
}
