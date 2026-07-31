package com.feanor114.configstore.model;

import java.time.Instant;

/**
 * Payload broadcast to SSE subscribers and webhook endpoints when a flag
 * or config entry is created, updated, or deleted.
 */
public record ChangeEvent(
        EventType  type,
        EntityKind kind,
        String     key,
        Object     payload,
        Instant    occurredAt
) {
    public enum EventType  { CREATED, UPDATED, DELETED }
    public enum EntityKind { FEATURE_FLAG, CONFIG_ENTRY }

    public static ChangeEvent of(EventType type, EntityKind kind, String key, Object payload) {
        return new ChangeEvent(type, kind, key, payload, Instant.now());
    }
}
