package com.faircourt.gateway.routing;

import java.util.Set;
import org.springframework.http.HttpMethod;

/**
 * One line of the gateway route table (AD-14): which HTTP methods on which path, who may call it, and where it goes.
 * {@code targetUrl == null} means the gateway answers the route itself (e.g. the CSRF bootstrap). The same line drives
 * both the security rule and the proxy route, so a route cannot be forwarded without an access rule, and a read-only
 * route cannot be used for writes.
 *
 * <p>{@code audience} is the target service's name ({@code spring.application.name}); the identity token of a
 * forwarded {@link RouteAccess#HOST} route is issued for it only (Attendance management design 3.2). It is
 * {@code null} for local routes.
 *
 * <p>{@code tokenMode} declares what identity token the route carries: {@code REQUIRED} on forwarded host routes,
 * {@code OPTIONAL} (a token only when an account is signed in) on the public game list alone, {@code NONE} everywhere
 * else (Game visibility design 3.6). It is declared, never inferred from the access kind.
 */
public record GatewayRoute(
        String id,
        Set<HttpMethod> methods,
        String pathPattern,
        RouteAccess access,
        String targetUrl,
        String audience,
        IdentityTokenFilter.Mode tokenMode) {

    public GatewayRoute {
        if (!pathPattern.startsWith("/api/v1/")) {
            throw new IllegalArgumentException("Gateway routes must be under /api/v1/: " + pathPattern);
        }
        if (methods.isEmpty()) {
            throw new IllegalArgumentException("Gateway route needs at least one HTTP method: " + id);
        }
        if (targetUrl != null && access == RouteAccess.HOST && audience == null) {
            throw new IllegalArgumentException("A forwarded host route needs an audience: " + id);
        }
        if (tokenMode == null) {
            throw new IllegalArgumentException("Gateway route needs a token mode: " + id);
        }
        if (targetUrl != null && access == RouteAccess.HOST && tokenMode != IdentityTokenFilter.Mode.REQUIRED) {
            throw new IllegalArgumentException("A forwarded host route needs a required token: " + id);
        }
        if (tokenMode == IdentityTokenFilter.Mode.REQUIRED && (targetUrl == null || audience == null)) {
            throw new IllegalArgumentException("A required token needs a forwarded route with an audience: " + id);
        }
        if (tokenMode == IdentityTokenFilter.Mode.OPTIONAL
                && (targetUrl == null
                        || audience == null
                        || access != RouteAccess.PUBLIC
                        || !methods.equals(Set.of(HttpMethod.GET)))) {
            throw new IllegalArgumentException(
                    "An optional token is only for a forwarded public GET route with an audience: " + id);
        }
        methods = Set.copyOf(methods);
    }

    /** A forwarded route without an identity token (public routes); no audience. */
    public GatewayRoute(String id, Set<HttpMethod> methods, String pathPattern, RouteAccess access, String targetUrl) {
        this(id, methods, pathPattern, access, targetUrl, null, IdentityTokenFilter.Mode.NONE);
    }

    /** A forwarded host route: the token is required. */
    public GatewayRoute(
            String id,
            Set<HttpMethod> methods,
            String pathPattern,
            RouteAccess access,
            String targetUrl,
            String audience) {
        this(
                id,
                methods,
                pathPattern,
                access,
                targetUrl,
                audience,
                access == RouteAccess.HOST ? IdentityTokenFilter.Mode.REQUIRED : IdentityTokenFilter.Mode.NONE);
    }

    public static GatewayRoute local(String id, HttpMethod method, String pathPattern, RouteAccess access) {
        return new GatewayRoute(id, Set.of(method), pathPattern, access, null, null, IdentityTokenFilter.Mode.NONE);
    }

    public boolean forwarded() {
        return targetUrl != null;
    }
}
