package com.feanor114.configstore.client;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.FeatureFlag;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lightweight HTTP client for embedding in other services that need to query a
 * running config-store instance.
 *
 * <p>This is a standalone Java class with no Spring dependency so it can be
 * dropped into any JVM project.  It communicates over HTTP and is stateless —
 * create one per base URL and reuse it.</p>
 *
 * <pre>{@code
 * ConfigStoreClient client = new ConfigStoreClient(
 *         "http://config-store:8080", System.getenv("CONFIGSTORE_API_KEY"));
 *
 * // Feature flag check
 * boolean darkMode = client.isFlagEnabled("dark-mode");
 *
 * // Config value
 * String timeout = client.getConfigValue("payments.timeout-ms").orElse("5000");
 * }</pre>
 */
public class ConfigStoreClient {

    /** Must match ApiKeyAuthFilter.HEADER on the server. */
    private static final String API_KEY_HEADER = "X-API-Key";

    private static final TypeReference<List<FeatureFlag>> FLAG_LIST_TYPE   = new TypeReference<>() {};
    private static final TypeReference<List<ConfigEntry>> CONFIG_LIST_TYPE = new TypeReference<>() {};

    private final String     baseUrl;
    private final String     apiKey;
    private final HttpClient http;
    private final ObjectMapper mapper;

    /**
     * @param apiKey the store's shared secret, sent as X-API-Key on every request.
     *               Required — the server answers 401 to everything without it, so
     *               there is no useful client that lacks one.
     */
    public ConfigStoreClient(String baseUrl, String apiKey) {
        this(baseUrl, apiKey, Duration.ofSeconds(5));
    }

    public ConfigStoreClient(String baseUrl, String apiKey, Duration timeout) {
        if (apiKey == null || apiKey.isBlank()) {
            // Failing here beats a client that constructs cleanly and then throws
            // "HTTP 401" from every call site with no hint as to why.
            throw new IllegalArgumentException(
                    "apiKey is required — the config store rejects unauthenticated requests");
        }
        this.baseUrl = baseUrl.replaceAll("/$", "");
        this.apiKey  = apiKey;
        this.http    = HttpClient.newBuilder().connectTimeout(timeout).build();
        this.mapper  = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    // ── Feature flags ──────────────────────────────────────────────────────

    public List<FeatureFlag> listFlags() {
        return get("/api/flags", FLAG_LIST_TYPE);
    }

    public Optional<FeatureFlag> getFlag(String name) {
        try {
            FeatureFlag flag = get("/api/flags/" + name, FeatureFlag.class);
            return Optional.ofNullable(flag);
        } catch (RuntimeException e) {
            if (e.getMessage() != null && e.getMessage().contains("404")) return Optional.empty();
            throw e;
        }
    }

    /**
     * Convenience helper — returns {@code false} if the flag doesn't exist.
     */
    public boolean isFlagEnabled(String name) {
        return getFlag(name).map(FeatureFlag::isEnabled).orElse(false);
    }

    // ── Config entries ─────────────────────────────────────────────────────

    public List<ConfigEntry> listConfig() {
        return get("/api/config", CONFIG_LIST_TYPE);
    }

    public Optional<ConfigEntry> getConfig(String key) {
        try {
            ConfigEntry entry = get("/api/config/" + key, ConfigEntry.class);
            return Optional.ofNullable(entry);
        } catch (RuntimeException e) {
            if (e.getMessage() != null && e.getMessage().contains("404")) return Optional.empty();
            throw e;
        }
    }

    public Optional<String> getConfigValue(String key) {
        return getConfig(key).map(ConfigEntry::getValue);
    }

    // ── Webhooks ───────────────────────────────────────────────────────────

    public void registerWebhook(String callbackUrl) {
        post("/api/webhooks", Map.of("url", callbackUrl));
    }

    // ── HTTP helpers ───────────────────────────────────────────────────────

    private <T> T get(String path, Class<T> type) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + path))
                    .header(API_KEY_HEADER, apiKey)
                    .GET()
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 404)
                throw new RuntimeException("404 Not Found: " + path);
            if (resp.statusCode() >= 400)
                throw new RuntimeException("HTTP " + resp.statusCode() + " for " + path);
            return mapper.readValue(resp.body(), type);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted", e);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private <T> T get(String path, TypeReference<T> type) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + path))
                    .header(API_KEY_HEADER, apiKey)
                    .GET()
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 400)
                throw new RuntimeException("HTTP " + resp.statusCode() + " for " + path);
            return mapper.readValue(resp.body(), type);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted", e);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void post(String path, Object body) {
        try {
            String json = mapper.writeValueAsString(body);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + path))
                    .header("Content-Type", "application/json")
                    .header(API_KEY_HEADER, apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            http.send(req, HttpResponse.BodyHandlers.discarding());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted", e);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
