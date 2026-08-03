package com.feanor114.configstore.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

/**
 * Cases use IP literals rather than hostnames wherever the assertion is about address
 * space, so the suite never depends on DNS or on what the network happens to look like
 * from the machine running it.
 */
class WebhookUrlPolicyTest {

    private WebhookUrlPolicy policy(String... allowedHosts) {
        return new WebhookUrlPolicy(List.of(allowedHosts));
    }

    // ── Schemes and shape ──────────────────────────────────────────────────

    @Test
    void rejectsNonHttpSchemes() {
        assertThatThrownBy(() -> policy().check("file:///etc/passwd"))
                .hasMessageContaining("http or https");
        assertThatThrownBy(() -> policy().check("gopher://8.8.8.8/"))
                .hasMessageContaining("http or https");
        assertThatThrownBy(() -> policy().check("jar:http://8.8.8.8/a!/b"))
                .hasMessageContaining("http or https");
    }

    @Test
    void rejectsEmbeddedCredentials() {
        assertThatThrownBy(() -> policy().check("http://user:pw@8.8.8.8/hook"))
                .hasMessageContaining("credentials");
    }

    @Test
    void rejectsBlankAndMalformed() {
        assertThatThrownBy(() -> policy().check(null)).hasMessageContaining("empty");
        assertThatThrownBy(() -> policy().check("   ")).hasMessageContaining("empty");
        // "http://" has no authority at all, so URI parsing rejects it before the
        // host check is reached — a different message, same refusal.
        assertThatThrownBy(() -> policy().check("http://")).hasMessageContaining("valid URI");
        // "http:///hook" parses cleanly but has an empty authority, which is the case
        // the explicit host check exists for.
        assertThatThrownBy(() -> policy().check("http:///hook")).hasMessageContaining("host");
    }

    // ── Address space ──────────────────────────────────────────────────────

    @Test
    void rejectsCloudMetadataEndpoint() {
        // The single most valuable SSRF target on any cloud host.
        assertThatThrownBy(() -> policy().check("http://169.254.169.254/latest/meta-data/"))
                .hasMessageContaining("link-local");
        assertThatThrownBy(() -> policy().check("http://metadata.google.internal/"))
                .hasMessageContaining("metadata");
    }

    @Test
    void rejectsLoopback() {
        assertThatThrownBy(() -> policy().check("http://127.0.0.1:8080/hook"))
                .hasMessageContaining("loopback");
        assertThatThrownBy(() -> policy().check("http://[::1]/hook"))
                .hasMessageContaining("loopback");
    }

    @Test
    void rejectsPrivateRanges() {
        assertThatThrownBy(() -> policy().check("http://10.0.0.5/hook")).hasMessageContaining("private");
        assertThatThrownBy(() -> policy().check("http://172.16.4.1/hook")).hasMessageContaining("private");
        assertThatThrownBy(() -> policy().check("http://192.168.1.1/hook")).hasMessageContaining("private");
    }

    @Test
    void rejectsWildcardAndUniqueLocalIpv6() {
        assertThatThrownBy(() -> policy().check("http://0.0.0.0/hook")).hasMessageContaining("private");
        assertThatThrownBy(() -> policy().check("http://[fd00::1]/hook")).hasMessageContaining("private");
    }

    @Test
    void rejectsUnresolvableHost() {
        // Fail closed: a name we cannot resolve cannot be shown to be external.
        assertThatThrownBy(() -> policy().check("http://svc.internal/hook"))
                .hasMessageContaining("allowed-hosts");
    }

    @Test
    void refusalNeverLeaksTheResolvedAddress() {
        // Echoing the address back would turn this endpoint into a DNS oracle for
        // mapping the internal network.
        assertThatThrownBy(() -> policy().check("http://192.168.1.1/hook"))
                .hasMessageNotContaining("192.168.1.1");
    }

    // ── Allowlist ──────────────────────────────────────────────────────────

    @Test
    void allowlistedHostIsAcceptedWithoutAddressCheck() {
        assertThatCode(() -> policy("svc.internal").check("http://svc.internal/hook"))
                .doesNotThrowAnyException();
    }

    @Test
    void allowlistIsCaseInsensitive() {
        assertThatCode(() -> policy("SVC.Internal").check("http://svc.INTERNAL/hook"))
                .doesNotThrowAnyException();
    }

    @Test
    void dottedAllowlistEntryMatchesSubdomainsAndTheBareDomain() {
        WebhookUrlPolicy p = policy(".svc.cluster.local");
        assertThatCode(() -> p.check("http://billing.svc.cluster.local/hook"))
                .doesNotThrowAnyException();
        assertThatCode(() -> p.check("http://svc.cluster.local/hook"))
                .doesNotThrowAnyException();
    }

    @Test
    void allowlistDoesNotMatchBySuffixAccident() {
        // "evil-svc.internal" must not slip through an entry for "svc.internal".
        assertThatThrownBy(() -> policy("svc.internal").check("http://evil-svc.internal/hook"))
                .hasMessageContaining("allowed-hosts");
    }

    @Test
    void allowlistDoesNotExcuseANonHttpScheme() {
        // The allowlist is about *which host*, not about bypassing every other rule.
        assertThatThrownBy(() -> policy("svc.internal").check("file://svc.internal/etc/passwd"))
                .hasMessageContaining("http or https");
    }

    // ── isAllowed wrapper ──────────────────────────────────────────────────

    @Test
    void isAllowedMirrorsCheckWithoutThrowing() {
        assertThat(policy().isAllowed("http://169.254.169.254/")).isFalse();
        assertThat(policy("svc.internal").isAllowed("http://svc.internal/hook")).isTrue();
    }
}
