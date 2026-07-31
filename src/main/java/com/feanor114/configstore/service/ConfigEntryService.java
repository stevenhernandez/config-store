package com.feanor114.configstore.service;

import com.feanor114.configstore.model.ChangeEvent;
import com.feanor114.configstore.model.ChangeEvent.EntityKind;
import com.feanor114.configstore.model.ChangeEvent.EventType;
import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.storage.StorageBackend;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class ConfigEntryService {

    private final StorageBackend            backend;
    private final ChangeNotificationService notifications;

    public ConfigEntryService(StorageBackend backend,
                              ChangeNotificationService notifications) {
        this.backend       = backend;
        this.notifications = notifications;
    }

    public List<ConfigEntry> listAll() {
        return backend.findAllConfig();
    }

    public Optional<ConfigEntry> get(String key) {
        return backend.findConfig(key);
    }

    /**
     * Creates or fully replaces a config entry.
     */
    public ConfigEntry upsert(ConfigEntry entry) {
        boolean exists = backend.findConfig(entry.getKey()).isPresent();
        ConfigEntry saved = backend.saveConfig(entry);
        notifications.publish(ChangeEvent.of(
                exists ? EventType.UPDATED : EventType.CREATED,
                EntityKind.CONFIG_ENTRY,
                entry.getKey(),
                saved));
        return saved;
    }

    /**
     * Updates just the value of an existing entry, preserving type and description.
     */
    public Optional<ConfigEntry> setValue(String key, String newValue) {
        return backend.findConfig(key).map(e -> {
            ConfigEntry updated = backend.saveConfig(e.withValue(newValue));
            notifications.publish(ChangeEvent.of(
                    EventType.UPDATED, EntityKind.CONFIG_ENTRY, key, updated));
            return updated;
        });
    }

    /**
     * @return true if the entry was found and deleted, false if it didn't exist
     */
    public boolean delete(String key) {
        if (!backend.deleteConfig(key)) return false;
        notifications.publish(ChangeEvent.of(
                EventType.DELETED, EntityKind.CONFIG_ENTRY, key, null));
        return true;
    }
}
