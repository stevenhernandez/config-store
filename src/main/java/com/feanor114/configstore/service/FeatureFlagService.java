package com.feanor114.configstore.service;

import com.feanor114.configstore.model.ChangeEvent;
import com.feanor114.configstore.model.ChangeEvent.EntityKind;
import com.feanor114.configstore.model.ChangeEvent.EventType;
import com.feanor114.configstore.model.FeatureFlag;
import com.feanor114.configstore.storage.StorageBackend;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class FeatureFlagService {

    private final StorageBackend            backend;
    private final ChangeNotificationService notifications;

    public FeatureFlagService(StorageBackend backend,
                              ChangeNotificationService notifications) {
        this.backend       = backend;
        this.notifications = notifications;
    }

    public List<FeatureFlag> listAll() {
        return backend.findAllFlags();
    }

    public Optional<FeatureFlag> get(String name) {
        return backend.findFlag(name);
    }

    /**
     * Creates a new flag or fully replaces an existing one.
     *
     * @return the saved flag
     */
    public FeatureFlag upsert(FeatureFlag flag) {
        boolean exists = backend.findFlag(flag.getName()).isPresent();
        FeatureFlag saved = backend.saveFlag(flag);
        notifications.publish(ChangeEvent.of(
                exists ? EventType.UPDATED : EventType.CREATED,
                EntityKind.FEATURE_FLAG,
                flag.getName(),
                saved));
        return saved;
    }

    /**
     * Toggles the enabled state of an existing flag.
     *
     * @return the updated flag, or empty if the flag doesn't exist
     */
    public Optional<FeatureFlag> setEnabled(String name, boolean enabled) {
        return backend.findFlag(name).map(f -> {
            FeatureFlag updated = backend.saveFlag(f.withEnabled(enabled));
            notifications.publish(ChangeEvent.of(
                    EventType.UPDATED, EntityKind.FEATURE_FLAG, name, updated));
            return updated;
        });
    }

    /**
     * @return true if the flag was found and deleted, false if it didn't exist
     */
    public boolean delete(String name) {
        if (!backend.deleteFlag(name)) return false;
        notifications.publish(ChangeEvent.of(
                EventType.DELETED, EntityKind.FEATURE_FLAG, name, null));
        return true;
    }
}
