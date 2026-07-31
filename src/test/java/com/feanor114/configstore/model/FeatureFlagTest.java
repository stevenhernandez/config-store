package com.feanor114.configstore.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class FeatureFlagTest {

    @Test
    void withEnabled_createsCopyWithNewState() {
        FeatureFlag original = new FeatureFlag("dark-mode", false, "desc");
        FeatureFlag updated  = original.withEnabled(true);

        assertThat(updated.isEnabled()).isTrue();
        assertThat(updated.getName()).isEqualTo("dark-mode");
        assertThat(updated.getDescription()).isEqualTo("desc");
    }

    @Test
    void withEnabled_doesNotMutateOriginal() {
        FeatureFlag original = new FeatureFlag("dark-mode", false, "");
        original.withEnabled(true);
        assertThat(original.isEnabled()).isFalse();
    }

    @Test
    void withDescription_createsCopyWithNewDescription() {
        FeatureFlag original = new FeatureFlag("f", true, "old");
        FeatureFlag updated  = original.withDescription("new");

        assertThat(updated.getDescription()).isEqualTo("new");
        assertThat(updated.getName()).isEqualTo("f");
        assertThat(updated.isEnabled()).isTrue();
    }

    @Test
    void updatedAt_isSet_onConstruction() {
        FeatureFlag flag = new FeatureFlag("f", true, "");
        assertThat(flag.getUpdatedAt()).isNotNull();
    }

    @Test
    void toString_containsNameAndEnabledState() {
        FeatureFlag flag = new FeatureFlag("dark-mode", true, "");
        assertThat(flag.toString()).contains("dark-mode", "true");
    }
}
