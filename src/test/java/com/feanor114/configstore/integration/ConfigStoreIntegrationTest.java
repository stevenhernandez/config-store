package com.feanor114.configstore.integration;

import com.feanor114.configstore.config.ApiKeyAuthFilter;
import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.ConfigEntry.ValueType;
import com.feanor114.configstore.model.FeatureFlag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Full-stack integration tests using the default IN_MEMORY backend.
 * Verifies REST → Service → Storage round-trips without any mocking.
 */
@SpringBootTest(properties = {
        "configstore.webhooks.allowed-hosts=localhost",
        "configstore.security.api-key=" + ConfigStoreIntegrationTest.API_KEY
})
@AutoConfigureMockMvc
class ConfigStoreIntegrationTest {

    static final String API_KEY = "integration-test-key";

    @Autowired MockMvc mvc;

    /**
     * Puts the key on every request in this class. @AutoConfigureMockMvc already
     * applies the real filter chain once Spring Security is on the classpath, so
     * without this every test here would 401. These tests are about behaviour;
     * SecurityConfigTest covers the credential itself.
     */
    @TestConfiguration
    static class ApiKeyOnEveryRequest {
        @Bean
        MockMvcBuilderCustomizer withApiKey() {
            return builder -> builder.defaultRequest(
                    get("/").header(ApiKeyAuthFilter.HEADER, API_KEY));
        }
    }

    // ── Feature flag round-trip ────────────────────────────────────────────

    @Test
    void featureFlag_crudRoundTrip() throws Exception {
        // Create
        mvc.perform(put("/api/flags/int-test-flag")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false,\"description\":\"Integration test flag\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("int-test-flag"))
                .andExpect(jsonPath("$.enabled").value(false));

        // Read
        mvc.perform(get("/api/flags/int-test-flag"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Integration test flag"));

        // Toggle
        mvc.perform(patch("/api/flags/int-test-flag/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));

        // List contains it
        mvc.perform(get("/api/flags"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'int-test-flag')]").exists());

        // Delete
        mvc.perform(delete("/api/flags/int-test-flag"))
                .andExpect(status().isNoContent());

        // Confirm gone
        mvc.perform(get("/api/flags/int-test-flag"))
                .andExpect(status().isNotFound());
    }

    // ── Config entry round-trip ────────────────────────────────────────────

    @Test
    void configEntry_crudRoundTrip() throws Exception {
        // Create
        mvc.perform(put("/api/config/int.timeout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"3000\",\"valueType\":\"INTEGER\",\"description\":\"timeout\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.key").value("int.timeout"))
                .andExpect(jsonPath("$.valueType").value("INTEGER"));

        // Read
        mvc.perform(get("/api/config/int.timeout"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("3000"));

        // Patch value
        mvc.perform(patch("/api/config/int.timeout/value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"9000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("9000"));

        // Delete
        mvc.perform(delete("/api/config/int.timeout"))
                .andExpect(status().isNoContent());

        // Confirm gone
        mvc.perform(get("/api/config/int.timeout"))
                .andExpect(status().isNotFound());
    }

    // ── Webhook round-trip ─────────────────────────────────────────────────

    @Test
    void webhook_registerAndRemove() throws Exception {
        // Loopback is refused by default; the class-level allowed-hosts property opts
        // localhost back in, which is what a real deployment does for its own sibling
        // services. Without that property this registration would 400 — see
        // webhook_registerToInternalAddress_isRejected below.
        String url = "http://localhost:9999/hook";

        mvc.perform(post("/api/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"" + url + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("registered"));

        mvc.perform(get("/api/webhooks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@  == '" + url + "')]").exists());

        mvc.perform(delete("/api/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"" + url + "\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void webhook_registerToInternalAddress_isRejected() throws Exception {
        // Webhook registration is open and delivers config values, so an unfiltered
        // URL is both an SSRF primitive and an exfiltration channel. 169.254.169.254
        // is the cloud metadata endpoint — the highest-value target of the two.
        mvc.perform(post("/api/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://169.254.169.254/latest/meta-data/\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("rejected"));

        mvc.perform(get("/api/webhooks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@ == 'http://169.254.169.254/latest/meta-data/')]")
                        .doesNotExist());
    }

    @Test
    void webhook_registerNonHttpScheme_isRejected() throws Exception {
        mvc.perform(post("/api/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"file:///etc/passwd\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("rejected"));
    }

    // ── 404 edge cases ─────────────────────────────────────────────────────

    @Test
    void getFlag_notFound_returns404() throws Exception {
        mvc.perform(get("/api/flags/nonexistent-xxxx"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getConfig_notFound_returns404() throws Exception {
        mvc.perform(get("/api/config/nonexistent.xxxx"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteFlag_notFound_returns404() throws Exception {
        mvc.perform(delete("/api/flags/nonexistent-xxxx"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteConfig_notFound_returns404() throws Exception {
        mvc.perform(delete("/api/config/nonexistent.xxxx"))
                .andExpect(status().isNotFound());
    }
}
