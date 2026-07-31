package com.feanor114.configstore.storage;

import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.ConfigEntry.ValueType;
import com.feanor114.configstore.model.FeatureFlag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class InMemoryStorageBackendTest {

    private InMemoryStorageBackend backend;

    @BeforeEach
    void setUp() {
        backend = new InMemoryStorageBackend();
    }

    // ── Feature flags ──────────────────────────────────────────────────────

    @Test
    void saveAndFindFlag() {
        FeatureFlag flag = new FeatureFlag("dark-mode", true, "Dark UI");
        backend.saveFlag(flag);

        assertThat(backend.findFlag("dark-mode")).hasValue(flag);
    }

    @Test
    void findFlag_missingKey_returnsEmpty() {
        assertThat(backend.findFlag("does-not-exist")).isEmpty();
    }

    @Test
    void findAllFlags_returnsAllSaved() {
        backend.saveFlag(new FeatureFlag("f1", true,  "one"));
        backend.saveFlag(new FeatureFlag("f2", false, "two"));

        assertThat(backend.findAllFlags()).hasSize(2)
                .extracting(FeatureFlag::getName)
                .containsExactlyInAnyOrder("f1", "f2");
    }

    @Test
    void saveFlag_overwritesExisting() {
        backend.saveFlag(new FeatureFlag("dark-mode", false, "off"));
        backend.saveFlag(new FeatureFlag("dark-mode", true,  "on"));

        assertThat(backend.findFlag("dark-mode").map(FeatureFlag::isEnabled)).hasValue(true);
    }

    @Test
    void deleteFlag_existingKey_returnsTrueAndRemoves() {
        backend.saveFlag(new FeatureFlag("dark-mode", true, ""));
        assertThat(backend.deleteFlag("dark-mode")).isTrue();
        assertThat(backend.findFlag("dark-mode")).isEmpty();
    }

    @Test
    void deleteFlag_missingKey_returnsFalse() {
        assertThat(backend.deleteFlag("ghost")).isFalse();
    }

    @Test
    void findAllFlags_afterDelete_doesNotContainDeleted() {
        backend.saveFlag(new FeatureFlag("f1", true, ""));
        backend.saveFlag(new FeatureFlag("f2", true, ""));
        backend.deleteFlag("f1");

        assertThat(backend.findAllFlags()).extracting(FeatureFlag::getName)
                .containsOnly("f2");
    }

    // ── Config entries ─────────────────────────────────────────────────────

    @Test
    void saveAndFindConfig() {
        ConfigEntry entry = new ConfigEntry("timeout", "5000", ValueType.INTEGER, "ms");
        backend.saveConfig(entry);

        assertThat(backend.findConfig("timeout")).hasValue(entry);
    }

    @Test
    void findConfig_missingKey_returnsEmpty() {
        assertThat(backend.findConfig("nope")).isEmpty();
    }

    @Test
    void findAllConfig_returnsAllSaved() {
        backend.saveConfig(new ConfigEntry("k1", "v1", ValueType.STRING,  ""));
        backend.saveConfig(new ConfigEntry("k2", "42", ValueType.INTEGER, ""));

        assertThat(backend.findAllConfig()).hasSize(2)
                .extracting(ConfigEntry::getKey)
                .containsExactlyInAnyOrder("k1", "k2");
    }

    @Test
    void saveConfig_overwritesExisting() {
        backend.saveConfig(new ConfigEntry("k", "old", ValueType.STRING, ""));
        backend.saveConfig(new ConfigEntry("k", "new", ValueType.STRING, ""));

        assertThat(backend.findConfig("k").map(ConfigEntry::getValue)).hasValue("new");
    }

    @Test
    void deleteConfig_existingKey_returnsTrueAndRemoves() {
        backend.saveConfig(new ConfigEntry("k", "v", ValueType.STRING, ""));
        assertThat(backend.deleteConfig("k")).isTrue();
        assertThat(backend.findConfig("k")).isEmpty();
    }

    @Test
    void deleteConfig_missingKey_returnsFalse() {
        assertThat(backend.deleteConfig("ghost")).isFalse();
    }

    @Test
    void findAllConfig_returnsSnapshot_notLiveView() {
        backend.saveConfig(new ConfigEntry("k", "v", ValueType.STRING, ""));
        var snapshot = backend.findAllConfig();

        backend.saveConfig(new ConfigEntry("k2", "v2", ValueType.STRING, ""));

        assertThat(snapshot).hasSize(1); // snapshot is not affected
    }
}
