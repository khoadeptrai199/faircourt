package com.faircourt.gateway.security;

import com.faircourt.common.web.JsonSecurityHandlers;
import com.faircourt.gateway.account.AbsoluteSessionTimeoutFilter;
import com.faircourt.gateway.account.AuthClient;
import com.faircourt.gateway.account.RequestBodyLimitFilter;
import com.faircourt.gateway.account.SessionRevalidationFilter;
import com.faircourt.gateway.ratelimit.ClientAddress;
import com.faircourt.gateway.ratelimit.RateLimitFilter;
import com.faircourt.gateway.ratelimit.RateLimitProperties;
import com.faircourt.gateway.ratelimit.RateLimiter;
import com.faircourt.gateway.routing.GatewayRoute;
import com.faircourt.gateway.routing.GatewayRouteTable;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.HeaderWriter;
import org.springframework.security.web.header.HeaderWriterFilter;
import org.springframework.security.web.header.writers.CrossOriginOpenerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.CrossOriginResourcePolicyHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;

/**
 * First gate for every browser request (blueprint section 15; AD-14).
 *
 * <ul>
 *   <li>Health is public; each route in the {@link GatewayRouteTable} gets its access rule ({@code PUBLIC}: anyone,
 *       {@code ACCOUNT}: a signed-in account); everything else is denied (anonymous → 401 JSON, so unknown routes are
 *       not revealed).
 *   <li>CSRF stays enabled for every write (blueprint section 0); the token lives in the gateway's HTTP session
 *       (owner decision 2026-11-17) and is bootstrapped by {@code GET /api/v1/auth/csrf}.
 *   <li>The signed-in account is kept in the HTTP session ({@link SecurityContextRepository}); a login also ends after an
 *       absolute time ({@link AbsoluteSessionTimeoutFilter}), on top of the idle timeout of the servlet session.
 *   <li>No CORS configuration: the browser reaches the gateway on the same origin through the Vite proxy.
 * </ul>
 */
@Configuration
public class GatewaySecurityConfig {

    /** Design 5.1: an API answer must never be framed or load anything. */
    static final String API_CSP = "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

    /** Design 5.1; geolocation stays on for "Use my location" on Find a game. */
    static final String PERMISSIONS_POLICY =
            "geolocation=(self), camera=(), microphone=(), payment=(), usb=(), interest-cohort=()";

    private static HeaderWriter noStoreForApi() {
        return (request, response) -> {
            if (request.getRequestURI().startsWith("/api/")) {
                response.setHeader("Cache-Control", "no-store");
            }
        };
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            GatewayRouteTable table,
            SecurityContextRepository contextRepository,
            Clock clock,
            AuthClient authClient,
            RateLimiter rateLimiter,
            RateLimitProperties rateLimitProperties,
            ClientAddress clientAddress,
            SecurityHeadersProperties headerProperties,
            @Value("${faircourt.account.absolute-timeout}") Duration absoluteTimeout,
            @Value("${faircourt.account.session-recheck-interval}") Duration recheckInterval)
            throws Exception {
        JsonSecurityHandlers handlers = new JsonSecurityHandlers();
        http.headers(headers -> {
                    // Security baseline design 5.1. The writers run when a response is committed, so error answers
                    // (401, 404, 429) carry them too.
                    headers.contentTypeOptions(Customizer.withDefaults());
                    headers.referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER));
                    headers.crossOriginOpenerPolicy(
                            c -> c.policy(CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy.SAME_ORIGIN));
                    headers.crossOriginResourcePolicy(
                            c -> c.policy(CrossOriginResourcePolicyHeaderWriter.CrossOriginResourcePolicy.SAME_ORIGIN));
                    headers.contentSecurityPolicy(c -> c.policyDirectives(API_CSP));
                    headers.addHeaderWriter(new StaticHeadersWriter("Permissions-Policy", PERMISSIONS_POLICY));
                    // Replaces Spring's default cache-control writer: exactly "no-store" on every API answer.
                    headers.cacheControl(cache -> cache.disable());
                    headers.addHeaderWriter(noStoreForApi());
                    // The default HSTS writer only writes on HTTPS; the setting decides, so it is written whenever on.
                    headers.httpStrictTransportSecurity(hsts -> hsts.disable());
                    if (headerProperties.hsts()) {
                        headers.addHeaderWriter(new StaticHeadersWriter(
                                "Strict-Transport-Security", "max-age=31536000; includeSubDomains"));
                    }
                })
                // After the header writer (a 429 carries the headers), before authentication and body parsing.
                .addFilterAfter(
                        new RateLimitFilter(rateLimiter, rateLimitProperties, clientAddress, table),
                        HeaderWriterFilter.class)
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers("/actuator/health", "/actuator/health/**")
                            .permitAll();
                    for (GatewayRoute route : table.routes()) {
                        for (HttpMethod method : route.methods()) {
                            switch (route.access()) {
                                case PUBLIC ->
                                    auth.requestMatchers(method, route.pathPattern())
                                            .permitAll();
                                case ACCOUNT, HOST ->
                                    auth.requestMatchers(method, route.pathPattern())
                                            .authenticated();
                                // Account or guest cookie: the controller reads the cookie and answers 401 itself.
                                case PLAYER ->
                                    auth.requestMatchers(method, route.pathPattern())
                                            .permitAll();
                            }
                        }
                    }
                    auth.anyRequest().denyAll();
                })
                // The signed-in account lives in the HTTP session; the login controller saves it there explicitly.
                .securityContext(context -> context.securityContextRepository(contextRepository))
                // Ends a login after the absolute time; runs before the session's security context is read.
                .addFilterBefore(
                        new AbsoluteSessionTimeoutFilter(clock, absoluteTimeout), SecurityContextHolderFilter.class)
                // The anonymous login, password reset and guest check-in requests and the host listing request have a
                // small body limit, checked before anything is parsed.
                .addFilterBefore(
                        new RequestBodyLimitFilter(
                                "/api/v1/auth/login",
                                "/api/v1/auth/password/forgot",
                                "/api/v1/auth/password/reset",
                                "/api/v1/auth/signup/code",
                                "/api/v1/auth/signup",
                                "/api/v1/public/games/*/guests",
                                "/api/v1/host/games/*/listing"),
                        CsrfFilter.class)
                // After a password change the account's sessions end: asked of auth-service at most once per interval.
                .addFilterAfter(
                        new SessionRevalidationFilter(clock, authClient, recheckInterval),
                        SecurityContextHolderFilter.class)
                // API only: never save a denied request into a new session (no login redirect to replay).
                .requestCache(cache -> cache.disable())
                .exceptionHandling(e -> e.authenticationEntryPoint(handlers).accessDeniedHandler(handlers));
        return http.build();
    }
}
