package com.faircourt.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;

/**
 * Response headers of the gateway (Security baseline design 5.1): present on success answers and on error answers
 * written by the security chain (401) and by a service (404), with {@code Cache-Control: no-store} on every API answer.
 * The 429 answer is checked in {@link RateLimitIT}; HSTS switched on in {@link SecurityHeadersHstsIT}.
 */
class SecurityHeadersIT extends GuestTestBase {

    static void assertSecurityHeaders(HttpResponse<String> response) {
        assertThat(response.headers().allValues("X-Content-Type-Options")).containsExactly("nosniff");
        assertThat(response.headers().allValues("Referrer-Policy")).containsExactly("no-referrer");
        assertThat(response.headers().allValues("Cross-Origin-Opener-Policy")).containsExactly("same-origin");
        assertThat(response.headers().allValues("Cross-Origin-Resource-Policy")).containsExactly("same-origin");
        assertThat(response.headers().allValues("Permissions-Policy"))
                .containsExactly(
                        "geolocation=(self), camera=(), microphone=(), payment=(), usb=(), interest-cohort=()");
        assertThat(response.headers().allValues("Content-Security-Policy"))
                .containsExactly("default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'");
        assertThat(response.headers().allValues("Cache-Control")).containsExactly("no-store");
    }

    @Test
    void aSuccessAnswerCarriesTheWholeHeaderSet() throws Exception {
        HttpResponse<String> response = get("/api/v1/test/echo");

        assertThat(response.statusCode()).isEqualTo(200);
        assertSecurityHeaders(response);
        assertThat(response.headers().firstValue("Strict-Transport-Security")).isEmpty();
    }

    @Test
    void theCsrfBootstrapAnswerAnsweredByTheGatewayItselfCarriesTheSet() throws Exception {
        HttpResponse<String> response = get("/api/v1/auth/csrf");

        assertThat(response.statusCode()).isEqualTo(200);
        assertSecurityHeaders(response);
    }

    @Test
    void hstsIsNotSentByDefault() throws Exception {
        assertThat(get("/api/v1/auth/csrf").headers().firstValue("Strict-Transport-Security"))
                .isEmpty();
    }

    @Test
    void anUnauthenticatedHostRouteAnswers401WithTheSameHeaders() throws Exception {
        HttpResponse<String> response = get("/api/v1/host/games");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("\"code\":\"UNAUTHENTICATED\"").contains("\"requestId\"");
        assertSecurityHeaders(response);
    }

    @Test
    void anUnknownPathAnswers401WithTheSameHeaders() throws Exception {
        HttpResponse<String> response = get("/api/v1/does-not-exist");

        assertThat(response.statusCode()).isEqualTo(401);
        assertSecurityHeaders(response);
    }

    @Test
    void aNotFoundAnswerFromAServiceCarriesTheSameHeaders() throws Exception {
        HttpResponse<String> response = checkIn(StubService.UNKNOWN_GAME_CODE, guestJson("Mai"));

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("\"code\":\"NOT_FOUND\"").contains("\"requestId\"");
        assertSecurityHeaders(response);
    }
}
