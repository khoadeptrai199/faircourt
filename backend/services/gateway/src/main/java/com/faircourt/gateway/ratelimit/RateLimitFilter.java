package com.faircourt.gateway.ratelimit;

import com.faircourt.common.web.ApiError;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.gateway.routing.GatewayRoute;
import com.faircourt.gateway.routing.GatewayRouteTable;
import com.faircourt.gateway.routing.RequestPath;
import com.faircourt.gateway.routing.RouteAccess;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.OptionalLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.server.PathContainer;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Per-address request limit (Security baseline design 5.3). Runs inside the security filter chain after the header
 * writer (so the {@code 429} carries the security headers) and before authentication, CSRF and body parsing: the limit
 * is checked before the body is read and before any password is verified. The request ID filter runs even earlier.
 *
 * <p>The group is chosen by method and path: authentication writes, guest check-in, other public routes, everything
 * else. Over the limit the answer is {@code 429 TOO_MANY_REQUESTS} with {@code Retry-After}, the same shape the login
 * throttle uses, and one log line holds the group, the key kind and the <em>truncated</em> address (never an email).
 * Health checks are not limited; internal routes are never routed by the gateway.
 */
public final class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final PathPatternParser PARSER = PathPatternParser.defaultInstance;

    private static final PathPattern[] AUTH_WRITES = {
        PARSER.parse("/api/v1/auth/login"),
        PARSER.parse("/api/v1/auth/password/forgot"),
        PARSER.parse("/api/v1/auth/password/reset"),
        PARSER.parse("/api/v1/auth/signup/code"),
        PARSER.parse("/api/v1/auth/signup")
    };
    private static final PathPattern SIGNUP_CODE = PARSER.parse("/api/v1/auth/signup/code");
    private static final PathPattern GUEST_CHECK_IN = PARSER.parse("/api/v1/public/games/*/guests");

    private final RateLimiter limiter;
    private final RateLimitProperties properties;
    private final ClientAddress clientAddress;
    private final GatewayRouteTable table;

    public RateLimitFilter(
            RateLimiter limiter, RateLimitProperties properties, ClientAddress clientAddress, GatewayRouteTable table) {
        this.limiter = limiter;
        this.properties = properties;
        this.clientAddress = clientAddress;
        this.table = table;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return RequestPath.of(request).startsWith("/actuator/health");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String address = clientAddress.resolve(request);
        String group = groupOf(request);
        RateLimitProperties.Limit limit = limitOf(group);
        OptionalLong refused = limiter.tryAcquire(group + "|" + address, limit.limit(), limit.window());
        if (refused.isPresent()) {
            log.warn("Rate limit exceeded: group={} key=ip address={}", group, ClientAddress.truncate(address));
            write429(response, refused.getAsLong());
            return;
        }
        // Asking for a signup code has an extra, slower limit per address, checked in addition to the auth group (see
        // Public signup design D-5): 10 a minute alone would allow 600 mails an hour to different inboxes.
        if (isSignupCodeRequest(request)) {
            RateLimitProperties.Limit extra = properties.signupCode();
            OptionalLong extraRefused = limiter.tryAcquire("signup-code|" + address, extra.limit(), extra.window());
            if (extraRefused.isPresent()) {
                log.warn("Rate limit exceeded: group=signup-code key=ip address={}", ClientAddress.truncate(address));
                write429(response, extraRefused.getAsLong());
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static boolean isSignupCodeRequest(HttpServletRequest request) {
        return "POST".equals(request.getMethod())
                && SIGNUP_CODE.matches(PathContainer.parsePath(RequestPath.of(request)));
    }

    private String groupOf(HttpServletRequest request) {
        PathContainer path = PathContainer.parsePath(RequestPath.of(request));
        String method = request.getMethod();
        if ("POST".equals(method)) {
            for (PathPattern pattern : AUTH_WRITES) {
                if (pattern.matches(path)) {
                    return "auth";
                }
            }
            if (GUEST_CHECK_IN.matches(path)) {
                return "guest-check-in";
            }
        }
        for (GatewayRoute route : table.routes()) {
            if (route.access() == RouteAccess.PUBLIC
                    && route.methods().stream().anyMatch(m -> m.name().equals(method))
                    && PARSER.parse(route.pathPattern()).matches(path)) {
                return "public-reads";
            }
        }
        return "other";
    }

    private RateLimitProperties.Limit limitOf(String group) {
        return switch (group) {
            case "auth" -> properties.auth();
            case "guest-check-in" -> properties.guestCheckIn();
            case "public-reads" -> properties.publicReads();
            default -> properties.other();
        };
    }

    private static void write429(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        ErrorCode code = ErrorCode.TOO_MANY_REQUESTS;
        response.setStatus(code.status().value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(ApiError.of(code, code.defaultMessage()).toJson());
    }
}
