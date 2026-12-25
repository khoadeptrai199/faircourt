package com.faircourt.gateway.routing;

import java.util.List;
import java.util.Set;
import org.springframework.http.HttpMethod;

/**
 * The gateway's whole route table (AD-14): deny by default; only the routes listed here exist. Feature routes are added
 * here as features land. Internal routes ({@code /internal/**}) can never be listed: {@link GatewayRoute} accepts only
 * {@code /api/v1/}.
 */
public record GatewayRouteTable(List<GatewayRoute> routes) {

    /** Audience of the identity token for routes forwarded to playmatch-service (its {@code spring.application.name}). */
    static final String PLAYMATCH = "playmatch-service";

    public GatewayRouteTable {
        routes = List.copyOf(routes);
    }

    /**
     * @param playmatchUrl base URL of playmatch-service ({@code faircourt.services.playmatch-url})
     * @param authUrl base URL of auth-service ({@code faircourt.services.auth-url})
     */
    public static GatewayRouteTable production(String playmatchUrl, String authUrl) {
        return new GatewayRouteTable(List.of(
                GatewayRoute.local("csrf-bootstrap", HttpMethod.GET, "/api/v1/auth/csrf", RouteAccess.PUBLIC),
                // Account login (blueprint sections 11, 13): answered by the gateway; the signed-in state is its
                // session.
                GatewayRoute.local("login", HttpMethod.POST, "/api/v1/auth/login", RouteAccess.PUBLIC),
                GatewayRoute.local("logout", HttpMethod.POST, "/api/v1/auth/logout", RouteAccess.ACCOUNT),
                GatewayRoute.local("me", HttpMethod.GET, "/api/v1/me", RouteAccess.ACCOUNT),
                // Password reset (owner approved 2026-11-18): anyone, POST only, forwarded to auth-service (CSRF token
                // still required).
                new GatewayRoute(
                        "password-forgot",
                        Set.of(HttpMethod.POST),
                        "/api/v1/auth/password/forgot",
                        RouteAccess.PUBLIC,
                        authUrl),
                new GatewayRoute(
                        "password-reset",
                        Set.of(HttpMethod.POST),
                        "/api/v1/auth/password/reset",
                        RouteAccess.PUBLIC,
                        authUrl),
                // Public signup (owner approved 2026-12-15): anyone, POST only, forwarded to auth-service.
                // The CSRF token is still required. Both steps are anonymous; the caller's identity is ignored.
                new GatewayRoute(
                        "signup-code",
                        Set.of(HttpMethod.POST),
                        "/api/v1/auth/signup/code",
                        RouteAccess.PUBLIC,
                        authUrl),
                new GatewayRoute("signup", Set.of(HttpMethod.POST), "/api/v1/auth/signup", RouteAccess.PUBLIC, authUrl),
                // Guest check-in (owner approved 2026-11-18): anyone, POST only, answered by the gateway itself (it
                // owns the guest cookie); CSRF token required.
                GatewayRoute.local(
                        "guest-check-in", HttpMethod.POST, "/api/v1/public/games/*/guests", RouteAccess.PUBLIC),
                // Member join and "my game" (blueprint section 13; My attendance design): answered by the gateway.
                // Join needs a signed-in account (CSRF token required); /me is for an account or a guest cookie.
                GatewayRoute.local("member-join", HttpMethod.POST, "/api/v1/games/*/join", RouteAccess.ACCOUNT),
                GatewayRoute.local("my-attendance", HttpMethod.GET, "/api/v1/games/*/me", RouteAccess.PLAYER),
                // Match-fit feedback (blueprint section 13; Match-fit feedback design 3.1): a participant answers once
                // per finished match; answered by the gateway (guest cookie), CSRF token required.
                GatewayRoute.local("my-feedback", HttpMethod.POST, "/api/v1/games/*/me/feedback", RouteAccess.PLAYER),
                // Public game page (blueprint sections 3, 13; OD-22): anyone, read-only.
                new GatewayRoute(
                        "public-game",
                        Set.of(HttpMethod.GET),
                        "/api/v1/public/games/*",
                        RouteAccess.PUBLIC,
                        playmatchUrl),
                // Game list and venue list (Game list design 3.1, 3.2): anyone, read-only. The list declares an
                // OPTIONAL token: a signed-in account also gets an identity token, so the list can show it more games
                // (Game visibility design 3.6). The exact path is distinct from "/api/v1/public/games/*" (one game).
                new GatewayRoute(
                        "public-games-list",
                        Set.of(HttpMethod.GET),
                        "/api/v1/public/games",
                        RouteAccess.PUBLIC,
                        playmatchUrl,
                        PLAYMATCH,
                        IdentityTokenFilter.Mode.OPTIONAL),
                new GatewayRoute(
                        "public-venues",
                        Set.of(HttpMethod.GET),
                        "/api/v1/public/venues",
                        RouteAccess.PUBLIC,
                        playmatchUrl),
                // Show in Discovery switch (Game list design 3.4): this game's host turns the listing on or off.
                new GatewayRoute(
                        "host-game-listing",
                        Set.of(HttpMethod.PATCH),
                        "/api/v1/host/games/*/listing",
                        RouteAccess.HOST,
                        playmatchUrl,
                        PLAYMATCH),
                // Host board (blueprint section 13; Host board design 3.1, 3.2): a signed-in account; the gateway adds
                // the identity token, playmatch-service checks that the account hosts the game.
                new GatewayRoute(
                        "host-board",
                        Set.of(HttpMethod.GET),
                        "/api/v1/host/games/*/board",
                        RouteAccess.HOST,
                        playmatchUrl,
                        PLAYMATCH),
                new GatewayRoute(
                        "host-games",
                        Set.of(HttpMethod.GET),
                        "/api/v1/host/games",
                        RouteAccess.HOST,
                        playmatchUrl,
                        PLAYMATCH),
                // Create game (blueprint section 13; Create game design 3.1): any signed-in account posts a game and
                // becomes its host. Distinct from "/api/v1/games/*/join" and "/api/v1/games/*/me" (one segment).
                new GatewayRoute(
                        "create-game",
                        Set.of(HttpMethod.POST),
                        "/api/v1/games",
                        RouteAccess.HOST,
                        playmatchUrl,
                        PLAYMATCH),
                // Attendance management (blueprint section 13; design 3.1): approve a guest or mark a player as left.
                new GatewayRoute(
                        "host-attendance",
                        Set.of(HttpMethod.PATCH),
                        "/api/v1/host/games/*/attendance/*",
                        RouteAccess.HOST,
                        playmatchUrl,
                        PLAYMATCH),
                // Match suggestions (blueprint section 13; design 3.1): read-only proposals for this game's host.
                new GatewayRoute(
                        "host-suggestions",
                        Set.of(HttpMethod.POST),
                        "/api/v1/host/games/*/suggestions",
                        RouteAccess.HOST,
                        playmatchUrl,
                        PLAYMATCH),
                // Host skill assessment (blueprint sections 4, 13; design 3.1): the host sets one player's level.
                new GatewayRoute(
                        "host-assessments",
                        Set.of(HttpMethod.POST),
                        "/api/v1/host/games/*/assessments",
                        RouteAccess.HOST,
                        playmatchUrl,
                        PLAYMATCH),
                // Match confirm (blueprint section 13; design 3.1): the host saves one PLANNED match.
                new GatewayRoute(
                        "host-matches",
                        Set.of(HttpMethod.POST),
                        "/api/v1/host/games/*/matches",
                        RouteAccess.HOST,
                        playmatchUrl,
                        PLAYMATCH),
                // Match start / finish / cancel (blueprint section 13; design 3): one route per action, so any other
                // action name stays unrouted.
                new GatewayRoute(
                        "host-match-start",
                        Set.of(HttpMethod.PATCH),
                        "/api/v1/host/matches/*/start",
                        RouteAccess.HOST,
                        playmatchUrl,
                        PLAYMATCH),
                new GatewayRoute(
                        "host-match-finish",
                        Set.of(HttpMethod.PATCH),
                        "/api/v1/host/matches/*/finish",
                        RouteAccess.HOST,
                        playmatchUrl,
                        PLAYMATCH),
                new GatewayRoute(
                        "host-match-cancel",
                        Set.of(HttpMethod.PATCH),
                        "/api/v1/host/matches/*/cancel",
                        RouteAccess.HOST,
                        playmatchUrl,
                        PLAYMATCH)));
    }
}
