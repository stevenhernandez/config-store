package com.feanor114.configstore.storage;

import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.FeatureFlag;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory backend.  State is lost on restart — ideal for
 * tests and local development.
 *
 * <p>Activated by setting {@code configstore.storage.type=IN_MEMORY} (default).</p>
 */
@Component
@ConditionalOnProperty(name = "configstore.storage.type",
                       havingValue = "IN_MEMORY", matchIfMissing = true)
public class InMemoryStorageBackend implements StorageBackend {

    private final Map<String, FeatureFlag> flags  = new ConcurrentHashMap<>();
    private final Map<String, ConfigEntry> config = new ConcurrentHashMap<>();

    @Override
    public List<FeatureFlag> findAllFlags() {
        return new ArrayList<>(flags.values());
    }

    @Override
    public Optional<FeatureFlag> findFlag(String name) {
        return Optional.ofNullable(flags.get(name));
    }

    @Override
    public FeatureFlag saveFlag(FeatureFlag flag) {
        flags.put(flag.getName(), flag);
        return flag;
    }

    @Override
    public boolean deleteFlag(String name) {
        return flags.remove(name) != null;
    }

    @Override
    public List<ConfigEntry> findAllConfig() {
        return new ArrayList<>(config.values());
    }

    @Override
    public Optional<ConfigEntry> findConfig(String key) {
        return Optional.ofNullable(config.get(key));
    }

    @Override
    public ConfigEntry saveConfig(ConfigEntry entry) {
        config.put(entry.getKey(), entry);
        return entry;
    }

    @Override
    public boolean deleteConfig(String key) {
        return config.remove(key) != null;
    }
}
