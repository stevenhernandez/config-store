package com.feanor114.configstore.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Requires a shared key on every request. Nothing is public.
 *
 * <p>Unlike notification-service, this service has no exceptions to carve out: there
 * are no provider callbacks to receive and no actuator on the classpath, so there is
 * nothing that legitimately cannot present a credential. A config store's entire
 * surface is sensitive — the values it hands out are frequently the credentials other
 * services run on — so a blanket rule is both the safest and the most honest shape.</p>
 *
 * <h3>Two consequences worth knowing</h3>
 * <p><b>SSE.</b> {@code /api/events} now needs the header. A Java client sending it
 * via HttpClient is fine; a browser's {@code EventSource} cannot set custom headers at
 * all, so any browser-based subscriber will need a proxy that injects it.</p>
 *
 * <p><b>H2 console.</b> {@code spring.h2.console.enabled} is still true, but the
 * console is a browser UI and so cannot send the header either — it is now effectively
 * unreachable rather than, as before, an unauthenticated database shell on a service
 * holding production configuration. Turning it off outright is the better end state;
 * that is left as a deliberate choice rather than folded into an auth change.</p>
 */
@Configuration
public class SecurityConfig {

    private final String apiKey;

    public SecurityConfig(@Value("${configstore.security.api-key:}") String apiKey) {
        // Fail at startup rather than at the first request. A blank key would make
        // every path answer 401 — a wall that reads as a credential problem and takes
        // far longer to trace back to an unset environment variable.
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "configstore.security.api-key is not set. Provide it via the "
                            + "CONFIGSTORE_API_KEY environment variable — the service "
                            + "will not start without one.");
        }
        this.apiKey = apiKey;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // No browser, no cookies, no session — CSRF has nothing to protect, and
            // leaving it on would reject every POST from a service client.
            .csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .httpBasic(b -> b.disable())
            .formLogin(f -> f.disable())
            .logout(l -> l.disable())
            // Covers /api/**, the MCP endpoint at /mcp, and the H2 console alike. The
            // MCP tools call the same services the controllers do, so leaving /mcp open
            // would reopen everything this closes, one indirection along.
            .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
            // 401 with no WWW-Authenticate challenge: this is a machine API, and a
            // browser popping a login box for it helps nobody.
            .exceptionHandling(e -> e.authenticationEntryPoint(
                    new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .addFilterBefore(new ApiKeyAuthFilter(apiKey),
                    UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
