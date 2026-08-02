package com.feanor114.configstore.mcp;

import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.FeatureFlag;
import com.feanor114.configstore.service.ConfigEntryService;
import com.feanor114.configstore.service.FeatureFlagService;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * MCP tool surface for the config store.
 *
 * Delegates to the same services the REST controllers use, so the two surfaces cannot
 * drift apart in behaviour — including change-notification side effects, which fire
 * from the service layer rather than the controllers.
 *
 * Deliberately omitted: no delete tools. A config key or feature flag is read by other
 * running services, and deleting one is not something to hand a model that is guessing
 * from a natural-language instruction. Writes are limited to setting values on keys
 * that already exist, so a typo creates a failed lookup rather than a stray key.
 */
@Component
public class ConfigStoreMcpTools {

    private final ConfigEntryService configs;
    private final FeatureFlagService flags;

    public ConfigStoreMcpTools(ConfigEntryService configs, FeatureFlagService flags) {
        this.configs = configs;
        this.flags   = flags;
    }

    // ── Config entries ───────────────────────────────────────────────────────

    @McpTool(
        name = "list_config_entries",
        description = "List every configuration entry with its key, value, type and "
            + "description. Call this to discover which keys exist before reading or "
            + "setting one.")
    public List<ConfigEntry> listConfigEntries() {
        return configs.listAll();
    }

    @McpTool(
        name = "get_config_entry",
        description = "Read a single configuration entry by key.")
    public ConfigEntry getConfigEntry(
        @McpToolParam(description = "Configuration key, e.g. 'payment.timeout.ms'",
                      required = true) String key) {

        return configs.get(key).orElseThrow(
            () -> new IllegalArgumentException("No config entry with key: " + key));
    }

    @McpTool(
        name = "set_config_value",
        description = "Change the value of an existing configuration entry. The key must "
            + "already exist — this cannot create new keys. Returns the updated entry.")
    public ConfigEntry setConfigValue(
        @McpToolParam(description = "Configuration key to update", required = true) String key,
        @McpToolParam(description = "New value, as a string; it is coerced to the entry's "
                                  + "declared valueType", required = true) String value) {

        return configs.setValue(key, value).orElseThrow(
            () -> new IllegalArgumentException(
                "No config entry with key: " + key + " (this tool cannot create new keys)"));
    }

    // ── Feature flags ────────────────────────────────────────────────────────

    @McpTool(
        name = "list_feature_flags",
        description = "List every feature flag with its name, enabled state and description.")
    public List<FeatureFlag> listFeatureFlags() {
        return flags.listAll();
    }

    @McpTool(
        name = "get_feature_flag",
        description = "Read a single feature flag by name.")
    public FeatureFlag getFeatureFlag(
        @McpToolParam(description = "Flag name, e.g. 'checkout.new-flow'", required = true)
        String name) {

        return flags.get(name).orElseThrow(
            () -> new IllegalArgumentException("No feature flag named: " + name));
    }

    @McpTool(
        name = "set_feature_flag",
        description = "Enable or disable an existing feature flag. The flag must already "
            + "exist — this cannot create new flags. Returns the updated flag.")
    public FeatureFlag setFeatureFlag(
        @McpToolParam(description = "Flag name to update", required = true) String name,
        @McpToolParam(description = "True to enable, false to disable", required = true)
        boolean enabled) {

        return flags.setEnabled(name, enabled).orElseThrow(
            () -> new IllegalArgumentException(
                "No feature flag named: " + name + " (this tool cannot create new flags)"));
    }
}
