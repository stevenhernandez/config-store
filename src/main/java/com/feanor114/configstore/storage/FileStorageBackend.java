package com.feanor114.configstore.storage;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.FeatureFlag;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * JSON-file-backed storage.  All state is persisted to a single JSON file on
 * every write so the store survives process restarts.
 *
 * <p>Activated by setting {@code configstore.storage.type=FILE}.</p>
 *
 * <p>The file path is configured via {@code configstore.file.path}
 * (default: {@code ./config-store-data.json}).</p>
 */
@Component
@ConditionalOnProperty(name = "configstore.storage.type", havingValue = "FILE")
public class FileStorageBackend implements StorageBackend {

    private static final TypeReference<FileData> FILE_DATA_TYPE = new TypeReference<>() {};

    private final Path filePath;
    private final ObjectMapper mapper;
    private final ReadWriteLock lock = new ReentrantReadWriteLock();

    // In-memory working copies; kept in sync with the file on every write
    private final Map<String, FeatureFlag> flags  = new ConcurrentHashMap<>();
    private final Map<String, ConfigEntry> config = new ConcurrentHashMap<>();

    public FileStorageBackend(
            @Value("${configstore.file.path:./config-store-data.json}") String filePath) {
        this.filePath = Path.of(filePath);
        this.mapper   = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    @PostConstruct
    void load() {
        if (!Files.exists(filePath)) return;
        lock.writeLock().lock();
        try {
            FileData data = mapper.readValue(filePath.toFile(), FILE_DATA_TYPE);
            if (data.flags()  != null) data.flags().forEach(f -> flags.put(f.getName(), f));
            if (data.config() != null) data.config().forEach(e -> config.put(e.getKey(), e));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to load config-store file: " + filePath, e);
        } finally {
            lock.writeLock().unlock();
        }
    }

    // ── Feature flags ──────────────────────────────────────────────────────

    @Override
    public List<FeatureFlag> findAllFlags() {
        lock.readLock().lock();
        try { return new ArrayList<>(flags.values()); }
        finally { lock.readLock().unlock(); }
    }

    @Override
    public Optional<FeatureFlag> findFlag(String name) {
        lock.readLock().lock();
        try { return Optional.ofNullable(flags.get(name)); }
        finally { lock.readLock().unlock(); }
    }

    @Override
    public FeatureFlag saveFlag(FeatureFlag flag) {
        lock.writeLock().lock();
        try {
            flags.put(flag.getName(), flag);
            persist();
            return flag;
        } finally { lock.writeLock().unlock(); }
    }

    @Override
    public boolean deleteFlag(String name) {
        lock.writeLock().lock();
        try {
            boolean removed = flags.remove(name) != null;
            if (removed) persist();
            return removed;
        } finally { lock.writeLock().unlock(); }
    }

    // ── Config entries ─────────────────────────────────────────────────────

    @Override
    public List<ConfigEntry> findAllConfig() {
        lock.readLock().lock();
        try { return new ArrayList<>(config.values()); }
        finally { lock.readLock().unlock(); }
    }

    @Override
    public Optional<ConfigEntry> findConfig(String key) {
        lock.readLock().lock();
        try { return Optional.ofNullable(config.get(key)); }
        finally { lock.readLock().unlock(); }
    }

    @Override
    public ConfigEntry saveConfig(ConfigEntry entry) {
        lock.writeLock().lock();
        try {
            config.put(entry.getKey(), entry);
            persist();
            return entry;
        } finally { lock.writeLock().unlock(); }
    }

    @Override
    public boolean deleteConfig(String key) {
        lock.writeLock().lock();
        try {
            boolean removed = config.remove(key) != null;
            if (removed) persist();
            return removed;
        } finally { lock.writeLock().unlock(); }
    }

    // ── Persistence ────────────────────────────────────────────────────────

    /** Must be called while holding the write lock. */
    private void persist() {
        try {
            FileData data = new FileData(
                    new ArrayList<>(flags.values()),
                    new ArrayList<>(config.values())
            );
            mapper.writerWithDefaultPrettyPrinter().writeValue(filePath.toFile(), data);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to persist config-store to " + filePath, e);
        }
    }

    /** JSON root object. */
    record FileData(List<FeatureFlag> flags, List<ConfigEntry> config) {}
}
