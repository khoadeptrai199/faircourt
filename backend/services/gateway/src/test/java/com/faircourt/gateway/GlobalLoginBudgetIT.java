package com.faircourt.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;

/**
 * Global failed-login budget (Security baseline design 5.3, decision D-2): 100 failed logins in 5 minutes, spread over
 * different emails and client addresses, spend the budget; the next login from a new address is refused.
 */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(
        properties = {
            "faircourt.rate-limit.failed-logins.limit=100",
            "faircourt.security.trusted-proxies=127.0.0.1/32,::1/128"
        })
class GlobalLoginBudgetIT extends BudgetTestBase {

    @Test
    void afterOneHundredFailuresForDifferentEmailsANewAddressGets429AndOneLogLineSaysWhy(CapturedOutput output)
            throws Exception {
        failLogins(99);
        HttpResponse<String> stillAllowed = loginFrom(freshAddress(), uniqueEmail(), StubService.ACCOUNT_PASSWORD);
        failLogins(1);
        String email = uniqueEmail();

        HttpResponse<String> refused = loginFrom(freshAddress(), email, StubService.ACCOUNT_PASSWORD);

        assertThat(stillAllowed.statusCode())
                .as("budget not yet spent after 99 failures")
                .isEqualTo(200);
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.body()).contains("\"code\":\"TOO_MANY_REQUESTS\"").doesNotContain(email);
        assertThat(refused.headers().firstValue("Retry-After"))
                .hasValueSatisfying(v -> assertThat(Integer.parseInt(v)).isBetween(1, 300));
        SecurityHeadersIT.assertSecurityHeaders(refused);
        assertThat(output.getAll())
                .contains("Login refused: global failed-login budget spent group=global-login key=global address=10.")
                .doesNotContain(email);
    }
}
