package com.feanor114.configstore.storage;

import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.FeatureFlag;

import java.util.List;
import java.util.Optional;

/**
 * Unified persistence interface for feature flags and configuration entries.
 *
 * <p>Implementations must be thread-safe. All write operations replace the
 * existing entity if the key/name already exists.</p>
 */
public interface StorageBackend {

    // ── Feature flags ──────────────────────────────────────────────────────

    List<FeatureFlag>      findAllFlags();
    Optional<FeatureFlag>  findFlag(String name);
    FeatureFlag            saveFlag(FeatureFlag flag);
    boolean                deleteFlag(String name);

    // ── Config entries ─────────────────────────────────────────────────────

    List<ConfigEntry>      findAllConfig();
    Optional<ConfigEntry>  findConfig(String key);
    ConfigEntry            saveConfig(ConfigEntry entry);
    boolean                deleteConfig(String key);
}
