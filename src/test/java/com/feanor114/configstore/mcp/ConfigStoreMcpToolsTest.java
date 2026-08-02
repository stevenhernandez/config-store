package com.feanor114.configstore.mcp;

import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.FeatureFlag;
import com.feanor114.configstore.service.ConfigEntryService;
import com.feanor114.configstore.service.FeatureFlagService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.McpTool;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConfigStoreMcpToolsTest {

    private ConfigEntryService configs;
    private FeatureFlagService flags;
    private ConfigStoreMcpTools tools;

    @BeforeEach
    void setUp() {
        configs = mock(ConfigEntryService.class);
        flags   = mock(FeatureFlagService.class);
        tools   = new ConfigStoreMcpTools(configs, flags);
    }

    private static ConfigEntry entry(String key, String value) {
        return new ConfigEntry(key, value, ConfigEntry.ValueType.STRING, "desc");
    }

    // ── Config entries ───────────────────────────────────────────────────────

    @Test
    void listConfigEntriesDelegates() {
        when(configs.listAll()).thenReturn(List.of(entry("a", "1"), entry("b", "2")));
        assertThat(tools.listConfigEntries()).hasSize(2);
    }

    @Test
    void getConfigEntryReturnsTheMatch() {
        ConfigEntry e = entry("payment.timeout.ms", "3000");
        when(configs.get("payment.timeout.ms")).thenReturn(Optional.of(e));

        assertThat(tools.getConfigEntry("payment.timeout.ms")).isSameAs(e);
    }

    @Test
    void getConfigEntryNamesTheMissingKey() {
        when(configs.get("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tools.getConfigEntry("nope"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("nope");
    }

    @Test
    void setConfigValueDelegatesAndReturnsUpdated() {
        ConfigEntry updated = entry("k", "new");
        when(configs.setValue("k", "new")).thenReturn(Optional.of(updated));

        assertThat(tools.setConfigValue("k", "new")).isSameAs(updated);
        verify(configs).setValue("k", "new");
    }

    @Test
    void setConfigValueOnUnknownKeySaysItCannotCreate() {
        // The failure message has to explain *why* it failed, or a model will retry the
        // same call expecting a create.
        when(configs.setValue("ghost", "v")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tools.setConfigValue("ghost", "v"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("ghost")
            .hasMessageContaining("cannot create");
    }

    @Test
    void setConfigValueDoesNotSwallowEmptyStrings() {
        // Clearing a value to "" is legitimate and must not be confused with a miss.
        ConfigEntry cleared = entry("k", "");
        when(configs.setValue("k", "")).thenReturn(Optional.of(cleared));

        assertThat(tools.setConfigValue("k", "").getValue()).isEmpty();
    }

    // ── Feature flags ────────────────────────────────────────────────────────

    @Test
    void listFeatureFlagsDelegates() {
        when(flags.listAll()).thenReturn(List.of(
            new FeatureFlag("a", true, "d"), new FeatureFlag("b", false, "d")));

        assertThat(tools.listFeatureFlags()).hasSize(2);
    }

    @Test
    void getFeatureFlagNamesTheMissingFlag() {
        when(flags.get("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tools.getFeatureFlag("ghost"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("ghost");
    }

    @Test
    void setFeatureFlagEnablesAndDisables() {
        FeatureFlag on  = new FeatureFlag("f", true,  "d");
        FeatureFlag off = new FeatureFlag("f", false, "d");
        when(flags.setEnabled("f", true)).thenReturn(Optional.of(on));
        when(flags.setEnabled("f", false)).thenReturn(Optional.of(off));

        assertThat(tools.setFeatureFlag("f", true).isEnabled()).isTrue();
        assertThat(tools.setFeatureFlag("f", false).isEnabled()).isFalse();
    }

    @Test
    void setFeatureFlagOnUnknownFlagSaysItCannotCreate() {
        when(flags.setEnabled("ghost", true)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tools.setFeatureFlag("ghost", true))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("ghost")
            .hasMessageContaining("cannot create");
    }

    // ── Tool surface ─────────────────────────────────────────────────────────

    @Test
    void everyExposedToolIsAnnotatedAndNamed() {
        List<String> names = new ArrayList<>();
        for (Method m : ConfigStoreMcpTools.class.getDeclaredMethods()) {
            McpTool ann = m.getAnnotation(McpTool.class);
            if (ann != null) names.add(ann.name());
        }
        assertThat(names).containsExactlyInAnyOrder(
            "list_config_entries", "get_config_entry", "set_config_value",
            "list_feature_flags", "get_feature_flag", "set_feature_flag");
    }

    @Test
    void noDeleteToolIsExposed() {
        // Config keys and flags are read by other running services. Deletion is not
        // something to hand a model working from a natural-language instruction.
        for (Method m : ConfigStoreMcpTools.class.getDeclaredMethods()) {
            McpTool ann = m.getAnnotation(McpTool.class);
            if (ann != null) {
                assertThat(ann.name()).doesNotContain("delete");
                assertThat(ann.name()).doesNotContain("remove");
            }
        }
    }
}
