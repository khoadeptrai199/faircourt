package com.faircourt.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** With {@code faircourt.security.hsts=true} every answer, error answers included, carries HSTS (design 5.1). */
@TestPropertySource(properties = "faircourt.security.hsts=true")
class SecurityHeadersHstsIT extends GatewayTestBase {

    private static final String HSTS = "max-age=31536000; includeSubDomains";

    @Test
    void hstsIsSentOnSuccessAndErrorAnswersWhenSwitchedOn() throws Exception {
        HttpResponse<String> ok = get("/api/v1/auth/csrf");
        HttpResponse<String> unauthorized = get("/api/v1/host/games");

        assertThat(ok.statusCode()).isEqualTo(200);
        assertThat(ok.headers().allValues("Strict-Transport-Security")).containsExactly(HSTS);
        assertThat(unauthorized.statusCode()).isEqualTo(401);
        assertThat(unauthorized.headers().allValues("Strict-Transport-Security"))
                .containsExactly(HSTS);
        SecurityHeadersIT.assertSecurityHeaders(ok);
    }
}
