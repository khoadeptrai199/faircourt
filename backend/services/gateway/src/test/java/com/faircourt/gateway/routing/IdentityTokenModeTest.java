package com.faircourt.gateway.routing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.faircourt.common.identity.IdentityToken;
import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.function.ServerRequest;

class IdentityTokenModeTest {

    private final GatewayRouteTable table = GatewayRouteTable.production("http://playmatch", "http://auth");

    @Test
    void onlyTheGameListIsOptionalEveryHostRouteIsRequiredAndAllOthersNeedNoToken() {
        for (GatewayRoute route : table.routes()) {
            IdentityTokenFilter.Mode mode = route.tokenMode();

            if (route.id().equals("public-games-list")) {
                assertThat(mode).as(route.id()).isEqualTo(IdentityTokenFilter.Mode.OPTIONAL);
            } else if (route.access() == RouteAccess.HOST) {
                assertThat(mode).as(route.id()).isEqualTo(IdentityTokenFilter.Mode.REQUIRED);
            } else {
                assertThat(mode).as(route.id()).isEqualTo(IdentityTokenFilter.Mode.NONE);
            }
        }
        assertThat(table.routes())
                .filteredOn(r -> r.tokenMode() == IdentityTokenFilter.Mode.OPTIONAL)
                .hasSize(1);
    }

    @Test
    void anOptionalTokenIsRefusedOnAnythingButAForwardedPublicGetRoute() {
        assertThatThrownBy(() -> new GatewayRoute(
                        "bad-post",
                        java.util.Set.of(org.springframework.http.HttpMethod.POST),
                        "/api/v1/public/x",
                        RouteAccess.PUBLIC,
                        "http://x",
                        "playmatch-service",
                        IdentityTokenFilter.Mode.OPTIONAL))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GatewayRoute(
                        "bad-host",
                        java.util.Set.of(org.springframework.http.HttpMethod.GET),
                        "/api/v1/host/x",
                        RouteAccess.HOST,
                        "http://x",
                        "playmatch-service",
                        IdentityTokenFilter.Mode.OPTIONAL))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void withoutAnAccountOptionalForwardsTheRequestUnchangedAndRequiredIs401() {
        SecurityContextHolder.clearContext();
        IdentityToken tokens = new IdentityToken("a-test-secret-that-is-long-enough-1234567890", Clock.systemUTC());
        ServerRequest request =
                ServerRequest.create(new MockHttpServletRequest("GET", "/api/v1/public/games"), List.of());

        assertThat(new IdentityTokenFilter(tokens, IdentityTokenFilter.Mode.OPTIONAL, "playmatch-service")
                        .apply(request))
                .isSameAs(request);
        assertThat(new IdentityTokenFilter(tokens, IdentityTokenFilter.Mode.NONE, null).apply(request))
                .isSameAs(request);
        assertThatThrownBy(() -> new IdentityTokenFilter(tokens, IdentityTokenFilter.Mode.REQUIRED, "playmatch-service")
                        .apply(request))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    }
}
