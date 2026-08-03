package com.feanor114.configstore.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Authenticates a request by a shared secret in the {@value #HEADER} header.
 *
 * <p>The filter only ever <em>grants</em> authentication. A missing or wrong key leaves
 * the security context empty and the request continues; the filter chain's
 * authorization rules are what reject it, keeping the public/private decision in one
 * readable place in {@link SecurityConfig}.</p>
 *
 * <p>This is a deliberate copy of the same class in notification-service. The two
 * services share no artifact, and inventing one for forty lines would couple their
 * release cycles for less benefit than it costs. If a third service needs it, that is
 * the point to extract a library rather than take a third copy.</p>
 */
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-API-Key";

    private final byte[] expected;

    public ApiKeyAuthFilter(String apiKey) {
        this.expected = apiKey.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String presented = request.getHeader(HEADER);
        if (presented != null && matches(presented)) {
            var auth = new UsernamePasswordAuthenticationToken(
                    "api-key-client", null,
                    AuthorityUtils.createAuthorityList("ROLE_API"));
            SecurityContextHolder.getContext().setAuthentication(auth);
        }
        chain.doFilter(request, response);
    }

    /**
     * {@link MessageDigest#isEqual} rather than {@code String.equals}: it does not
     * short-circuit on the first differing byte, so response timing does not leak how
     * much of a guess was right. Length still leaks, which is why the key wants to be
     * long and random rather than memorable.
     */
    private boolean matches(String presented) {
        return MessageDigest.isEqual(presented.getBytes(StandardCharsets.UTF_8), expected);
    }
}
