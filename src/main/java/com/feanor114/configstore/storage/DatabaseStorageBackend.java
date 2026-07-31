package com.feanor114.configstore.storage;

import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.FeatureFlag;
import com.feanor114.configstore.storage.jpa.ConfigEntryRepository;
import com.feanor114.configstore.storage.jpa.FeatureFlagRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA-backed storage.  Works with any database supported by Hibernate
 * (H2 for dev/test, PostgreSQL or MySQL in production).
 *
 * <p>Activated by setting {@code configstore.storage.type=DATABASE}.</p>
 */
@Component
@ConditionalOnProperty(name = "configstore.storage.type", havingValue = "DATABASE")
@Transactional
public class DatabaseStorageBackend implements StorageBackend {

    private final FeatureFlagRepository flagRepo;
    private final ConfigEntryRepository configRepo;

    public DatabaseStorageBackend(FeatureFlagRepository flagRepo,
                                  ConfigEntryRepository configRepo) {
        this.flagRepo   = flagRepo;
        this.configRepo = configRepo;
    }

    // ── Feature flags ──────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<FeatureFlag> findAllFlags() {
        return flagRepo.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FeatureFlag> findFlag(String name) {
        return flagRepo.findById(name);
    }

    @Override
    public FeatureFlag saveFlag(FeatureFlag flag) {
        return flagRepo.save(flag);
    }

    @Override
    public boolean deleteFlag(String name) {
        if (!flagRepo.existsById(name)) return false;
        flagRepo.deleteById(name);
        return true;
    }

    // ── Config entries ─────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<ConfigEntry> findAllConfig() {
        return configRepo.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ConfigEntry> findConfig(String key) {
        return configRepo.findById(key);
    }

    @Override
    public ConfigEntry saveConfig(ConfigEntry entry) {
        return configRepo.save(entry);
    }

    @Override
    public boolean deleteConfig(String key) {
        if (!configRepo.existsById(key)) return false;
        configRepo.deleteById(key);
        return true;
    }
}
