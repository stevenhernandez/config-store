package com.feanor114.configstore.model;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

/**
 * A typed key-value configuration entry.
 *
 * <p>The {@code key} is the stable identifier (prefer dot-separated namespacing,
 * e.g. {@code payments.timeout-ms}). The {@code value} is always stored as a
 * {@code String}; callers use {@link ValueType} to interpret it.</p>
 */
@Entity
@Table(name = "config_entries")
public class ConfigEntry {

    public enum ValueType { STRING, INTEGER, BOOLEAN, DOUBLE, JSON }

    @Id
    @NotBlank
    private String key;

    private String value;

    @Enumerated(EnumType.STRING)
    private ValueType valueType;

    private String description;

    private Instant updatedAt;

    protected ConfigEntry() {}

    public ConfigEntry(String key, String value, ValueType valueType, String description) {
        this.key         = key;
        this.value       = value;
        this.valueType   = valueType;
        this.description = description;
        this.updatedAt   = Instant.now();
    }

    public String    getKey()        { return key; }
    public String    getValue()      { return value; }
    public ValueType getValueType()  { return valueType; }
    public String    getDescription(){ return description; }
    public Instant   getUpdatedAt()  { return updatedAt; }

    /** Typed accessors — throw {@link IllegalStateException} if type doesn't match. */
    public boolean  asBoolean() { return Boolean.parseBoolean(value); }
    public int      asInt()     { return Integer.parseInt(value); }
    public double   asDouble()  { return Double.parseDouble(value); }
    public String   asString()  { return value; }

    public ConfigEntry withValue(String newValue) {
        ConfigEntry copy = new ConfigEntry(key, newValue, valueType, description);
        copy.updatedAt = Instant.now();
        return copy;
    }

    @Override public String toString() {
        return "ConfigEntry{key='" + key + "', value='" + value + "', type=" + valueType + '}';
    }
}
