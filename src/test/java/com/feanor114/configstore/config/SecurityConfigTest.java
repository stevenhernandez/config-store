package com.feanor114.configstore.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Pins the authentication boundary. This service has no public paths at all, so the
 * interesting assertions are that nothing slipped through — including the surfaces
 * that are not under /api/**.
 */
@SpringBootTest(properties = "configstore.security.api-key=" + SecurityConfigTest.KEY)
@AutoConfigureMockMvc
class SecurityConfigTest {

    static final String KEY = "correct-horse-battery-staple";

    @Autowired MockMvc mvc;

    // ── Closed ─────────────────────────────────────────────────────────────

    @Test
    void readingConfig_withoutKey_is401() throws Exception {
        // The values this returns are frequently the credentials other services run
        // on, which is why nothing here is readable anonymously.
        mvc.perform(get("/api/config")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/config/payments.timeout-ms")).andExpect(status().isUnauthorized());
    }

    @Test
    void writingConfig_withoutKey_is401() throws Exception {
        mvc.perform(put("/api/config/payments.timeout-ms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"1\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/config/payments.timeout-ms"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void flags_withoutKey_are401() throws Exception {
        mvc.perform(get("/api/flags")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/flags/dark-mode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void webhookRegistration_withoutKey_is401() throws Exception {
        // Defence in depth behind WebhookUrlPolicy: even a URL the policy would accept
        // should not be registrable by an anonymous caller.
        mvc.perform(post("/api/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com/hook\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void eventStream_withoutKey_is401() throws Exception {
        // The SSE feed carries every config change, so it is exactly as sensitive as
        // a read of the whole store.
        mvc.perform(get("/api/events")).andExpect(status().isUnauthorized());
    }

    @Test
    void mcpEndpoint_withoutKey_is401() throws Exception {
        // Outside /api/**, caught by anyRequest(). The MCP tools call the same
        // services the controllers do, so an open /mcp would reopen all of the above.
        mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void h2Console_isNotRegisteredAtAll() throws Exception {
        // Previously an unauthenticated database shell on a service whose tables hold
        // other services' credentials. Asserting 401 here would pass whether the
        // console were disabled or merely guarded, because the filter chain rejects
        // before routing. Authenticating first and expecting 404 is what distinguishes
        // the two: with a valid key, there is nothing there to serve.
        mvc.perform(get("/h2-console").header(ApiKeyAuthFilter.HEADER, KEY))
                .andExpect(status().isNotFound());
        mvc.perform(get("/h2-console/").header(ApiKeyAuthFilter.HEADER, KEY))
                .andExpect(status().isNotFound());
    }

    // ── Credential handling ────────────────────────────────────────────────

    @Test
    void wrongKey_is401() throws Exception {
        mvc.perform(get("/api/config").header(ApiKeyAuthFilter.HEADER, "not-the-key"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void keyWithCorrectPrefixButWrongTail_is401() throws Exception {
        // Guards against an accidental startsWith/prefix comparison creeping in.
        mvc.perform(get("/api/config")
                        .header(ApiKeyAuthFilter.HEADER, KEY.substring(0, KEY.length() - 1) + "X"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void emptyKeyHeader_is401() throws Exception {
        mvc.perform(get("/api/config").header(ApiKeyAuthFilter.HEADER, ""))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void correctKey_isAccepted() throws Exception {
        mvc.perform(get("/api/config").header(ApiKeyAuthFilter.HEADER, KEY))
                .andExpect(status().isOk());
    }

    // ── Startup contract ───────────────────────────────────────────────────

    @Test
    void blankKeyIsRejectedAtConstruction() {
        assertThatThrownBy(() -> new SecurityConfig("  "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CONFIGSTORE_API_KEY");
        assertThatThrownBy(() -> new SecurityConfig(null))
                .isInstanceOf(IllegalStateException.class);
    }
}
