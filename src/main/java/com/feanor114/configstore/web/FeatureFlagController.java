package com.feanor114.configstore.web;

import com.feanor114.configstore.model.FeatureFlag;
import com.feanor114.configstore.service.FeatureFlagService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST API for feature flags.
 *
 * <pre>
 * GET    /api/flags                  list all
 * GET    /api/flags/{name}           get one
 * PUT    /api/flags/{name}           upsert (create or replace)
 * PATCH  /api/flags/{name}/enabled   toggle enabled state
 * DELETE /api/flags/{name}           delete
 * </pre>
 */
@RestController
@RequestMapping("/api/flags")
public class FeatureFlagController {

    private final FeatureFlagService service;

    public FeatureFlagController(FeatureFlagService service) {
        this.service = service;
    }

    @GetMapping
    public List<FeatureFlag> listAll() {
        return service.listAll();
    }

    @GetMapping("/{name}")
    public ResponseEntity<FeatureFlag> get(@PathVariable String name) {
        return service.get(name)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{name}")
    public ResponseEntity<FeatureFlag> upsert(
            @PathVariable String name,
            @Valid @RequestBody UpsertRequest body) {
        boolean existed = service.get(name).isPresent();
        FeatureFlag flag = new FeatureFlag(name, body.enabled(), body.description());
        FeatureFlag saved = service.upsert(flag);
        return existed
                ? ResponseEntity.ok(saved)
                : ResponseEntity.status(201).body(saved);
    }

    @PatchMapping("/{name}/enabled")
    public ResponseEntity<FeatureFlag> setEnabled(
            @PathVariable String name,
            @RequestBody Map<String, Boolean> body) {
        Boolean enabled = body.get("enabled");
        if (enabled == null) return ResponseEntity.badRequest().build();
        return service.setEnabled(name, enabled)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{name}")
    public ResponseEntity<Void> delete(@PathVariable String name) {
        return service.delete(name)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    record UpsertRequest(boolean enabled, String description) {}
}
