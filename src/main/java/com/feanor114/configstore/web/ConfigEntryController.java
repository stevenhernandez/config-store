package com.feanor114.configstore.web;

import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.ConfigEntry.ValueType;
import com.feanor114.configstore.service.ConfigEntryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST API for configuration entries.
 *
 * <pre>
 * GET    /api/config                 list all
 * GET    /api/config/{key}           get one
 * PUT    /api/config/{key}           upsert (create or replace)
 * PATCH  /api/config/{key}/value     update value only
 * DELETE /api/config/{key}           delete
 * </pre>
 */
@RestController
@RequestMapping("/api/config")
public class ConfigEntryController {

    private final ConfigEntryService service;

    public ConfigEntryController(ConfigEntryService service) {
        this.service = service;
    }

    @GetMapping
    public List<ConfigEntry> listAll() {
        return service.listAll();
    }

    @GetMapping("/{key}")
    public ResponseEntity<ConfigEntry> get(@PathVariable String key) {
        return service.get(key)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{key}")
    public ResponseEntity<ConfigEntry> upsert(
            @PathVariable String key,
            @RequestBody UpsertRequest body) {
        boolean existed = service.get(key).isPresent();
        ValueType type = body.valueType() != null ? body.valueType() : ValueType.STRING;
        ConfigEntry entry = new ConfigEntry(key, body.value(), type, body.description());
        ConfigEntry saved = service.upsert(entry);
        return existed
                ? ResponseEntity.ok(saved)
                : ResponseEntity.status(201).body(saved);
    }

    @PatchMapping("/{key}/value")
    public ResponseEntity<ConfigEntry> setValue(
            @PathVariable String key,
            @RequestBody Map<String, String> body) {
        String value = body.get("value");
        if (value == null) return ResponseEntity.badRequest().build();
        return service.setValue(key, value)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{key}")
    public ResponseEntity<Void> delete(@PathVariable String key) {
        return service.delete(key)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    record UpsertRequest(String value, ValueType valueType, String description) {}
}
