package com.feanor114.configstore.model;

import com.feanor114.configstore.model.ConfigEntry.ValueType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.*;

class ConfigEntryTest {

    @ParameterizedTest
    @CsvSource({
            "true,  true",
            "false, false",
            "TRUE,  true",
    })
    void asBoolean_parsesCorrectly(String raw, boolean expected) {
        ConfigEntry e = new ConfigEntry("k", raw, ValueType.BOOLEAN, "");
        assertThat(e.asBoolean()).isEqualTo(expected);
    }

    @Test
    void asInt_parsesInteger() {
        ConfigEntry e = new ConfigEntry("k", "42", ValueType.INTEGER, "");
        assertThat(e.asInt()).isEqualTo(42);
    }

    @Test
    void asDouble_parsesDouble() {
        ConfigEntry e = new ConfigEntry("k", "3.14", ValueType.DOUBLE, "");
        assertThat(e.asDouble()).isCloseTo(3.14, within(0.0001));
    }

    @Test
    void asString_returnsRawValue() {
        ConfigEntry e = new ConfigEntry("k", "hello", ValueType.STRING, "");
        assertThat(e.asString()).isEqualTo("hello");
    }

    @Test
    void withValue_createsCopyWithNewValue() {
        ConfigEntry original = new ConfigEntry("k", "old", ValueType.STRING, "desc");
        ConfigEntry updated  = original.withValue("new");

        assertThat(updated.getValue()).isEqualTo("new");
        assertThat(updated.getKey()).isEqualTo("k");
        assertThat(updated.getValueType()).isEqualTo(ValueType.STRING);
        assertThat(updated.getDescription()).isEqualTo("desc");
    }

    @Test
    void withValue_doesNotMutateOriginal() {
        ConfigEntry original = new ConfigEntry("k", "old", ValueType.STRING, "");
        original.withValue("new");
        assertThat(original.getValue()).isEqualTo("old");
    }

    @Test
    void toString_containsKeyAndValue() {
        ConfigEntry e = new ConfigEntry("k", "v", ValueType.STRING, "");
        assertThat(e.toString()).contains("k", "v");
    }
}
