package com.feanor114.configstore.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

/**
 * A named boolean feature flag.
 *
 * <p>The {@code name} field is the stable identifier used across all storage backends
 * and in the REST API. It must be unique and URL-safe (prefer kebab-case).</p>
 */
@Entity
@Table(name = "feature_flags")
public class FeatureFlag {

    @Id
    @NotBlank
    private String name;

    private boolean enabled;

    private String description;

    private Instant updatedAt;

    protected FeatureFlag() {}

    public FeatureFlag(String name, boolean enabled, String description) {
        this.name        = name;
        this.enabled     = enabled;
        this.description = description;
        this.updatedAt   = Instant.now();
    }

    public String  getName()       { return name; }
    public boolean isEnabled()     { return enabled; }
    public String  getDescription(){ return description; }
    public Instant getUpdatedAt()  { return updatedAt; }

    public FeatureFlag withEnabled(boolean enabled) {
        FeatureFlag copy = new FeatureFlag(this.name, enabled, this.description);
        copy.updatedAt = Instant.now();
        return copy;
    }

    public FeatureFlag withDescription(String description) {
        FeatureFlag copy = new FeatureFlag(this.name, this.enabled, description);
        copy.updatedAt = Instant.now();
        return copy;
    }

    @Override public String toString() {
        return "FeatureFlag{name='" + name + "', enabled=" + enabled + '}';
    }
}
