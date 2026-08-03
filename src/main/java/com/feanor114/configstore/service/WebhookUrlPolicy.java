package com.feanor114.configstore.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Decides whether the store is willing to POST a {@code ChangeEvent} to a given URL.
 *
 * <h3>Why this exists</h3>
 * Webhook registration is an open endpoint, and the payloads it delivers are
 * configuration values — frequently the most sensitive strings a deployment holds.
 * Without a policy, {@code POST /api/webhooks} is two separate gifts to an attacker:
 * a server-side request forgery primitive that reaches anything the pod can route to
 * (cloud metadata endpoints, internal admin panels, databases speaking HTTP), and an
 * exfiltration channel that streams every subsequent config change off-box.
 *
 * <h3>What is refused</h3>
 * Non-HTTP schemes, embedded credentials, and any host that resolves into address
 * space that only means something from inside the network: loopback, link-local
 * (which is where AWS/GCP/Azure metadata lives at 169.254.169.254), private ranges,
 * wildcard, and multicast.
 *
 * <h3>The allowlist</h3>
 * Internal delivery is a legitimate use — most webhook consumers are sibling services
 * on a private network. Rather than pretend otherwise, {@code configstore.webhooks
 * .allowed-hosts} lets an operator name those hosts explicitly. A listed host is
 * accepted on the operator's authority without an address check, because naming it is
 * the trust decision. Entries beginning with a dot match any subdomain
 * ({@code .svc.cluster.local} matches {@code billing.svc.cluster.local}).
 *
 * <h3>Why callers check twice</h3>
 * A host that resolved to a public address at registration can resolve to
 * 169.254.169.254 a second later — DNS rebinding is not exotic, it is a TTL of zero.
 * Registration-time validation exists to give the caller a useful 400; the check that
 * actually protects anything is the one {@code ChangeNotificationService} runs
 * immediately before each delivery.
 */
@Component
public class WebhookUrlPolicy {

    private static final Logger log = LoggerFactory.getLogger(WebhookUrlPolicy.class);

    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");

    /**
     * Resolves to a link-local address, so the address check below already covers it.
     * Named anyway: the cost is one string comparison and the benefit is that the
     * refusal survives someone later deciding link-local is fine.
     */
    private static final Set<String> DENIED_HOSTS = Set.of(
            "metadata.google.internal",
            "metadata.goog");

    private final List<String> allowedHosts;

    public WebhookUrlPolicy(
            @Value("${configstore.webhooks.allowed-hosts:}") List<String> allowedHosts) {
        this.allowedHosts = allowedHosts.stream()
                .map(h -> h.trim().toLowerCase(Locale.ROOT))
                .filter(h -> !h.isEmpty())
                .toList();
    }

    /**
     * @throws IllegalArgumentException with a caller-safe reason if the URL is refused.
     *         The message names the rule, never the resolved address — echoing back
     *         what a hostname resolved to would make this endpoint a DNS oracle for
     *         mapping the internal network.
     */
    public void check(String url) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("Webhook URL must not be empty");
        }

        URI uri;
        try {
            uri = new URI(url.trim());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Webhook URL is not a valid URI");
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!ALLOWED_SCHEMES.contains(scheme)) {
            throw new IllegalArgumentException(
                    "Webhook URL must use http or https, not '" + scheme + "'");
        }

        if (uri.getUserInfo() != null) {
            throw new IllegalArgumentException(
                    "Webhook URL must not embed credentials");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("Webhook URL must include a host");
        }
        host = host.toLowerCase(Locale.ROOT);

        // An explicitly allowlisted host is accepted as-is: the operator naming it is
        // the trust decision, and re-resolving would only second-guess them.
        if (isAllowlisted(host)) {
            return;
        }

        if (DENIED_HOSTS.contains(host)) {
            throw new IllegalArgumentException(
                    "Webhook URL targets a cloud metadata endpoint");
        }

        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            // Fail closed. An unresolvable host cannot be shown to be external, and a
            // genuinely internal name that only resolves in-cluster belongs on the
            // allowlist where the decision is visible.
            throw new IllegalArgumentException(
                    "Webhook host '" + host + "' could not be resolved; add it to "
                            + "configstore.webhooks.allowed-hosts if it is internal");
        }

        for (InetAddress address : addresses) {
            if (isInternal(address)) {
                throw new IllegalArgumentException(
                        "Webhook URL resolves to a private, loopback or link-local "
                                + "address, which this service will not call");
            }
        }
    }

    /** Non-throwing form for the delivery path, which has no caller to report to. */
    public boolean isAllowed(String url) {
        try {
            check(url);
            return true;
        } catch (IllegalArgumentException e) {
            log.warn("Refusing webhook delivery to {}: {}", url, e.getMessage());
            return false;
        }
    }

    private boolean isAllowlisted(String host) {
        for (String allowed : allowedHosts) {
            if (allowed.startsWith(".")) {
                if (host.endsWith(allowed) || host.equals(allowed.substring(1))) return true;
            } else if (host.equals(allowed)) {
                return true;
            }
        }
        return false;
    }

    /**
     * True for address space that is only meaningful from inside the network.
     * {@code isSiteLocalAddress} covers 10/8, 172.16/12 and 192.168/16 for IPv4 and
     * fec0::/10 for IPv6; the unique-local check below covers fc00::/7, which replaced
     * it and which the JDK has no predicate for.
     */
    private boolean isInternal(InetAddress address) {
        if (address.isLoopbackAddress()      // 127/8, ::1
                || address.isLinkLocalAddress()   // 169.254/16 — cloud metadata, fe80::/10
                || address.isSiteLocalAddress()   // RFC 1918
                || address.isAnyLocalAddress()    // 0.0.0.0, ::
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        // IPv6 unique local (fc00::/7)
        return bytes.length == 16 && (bytes[0] & 0xFE) == 0xFC;
    }
}
