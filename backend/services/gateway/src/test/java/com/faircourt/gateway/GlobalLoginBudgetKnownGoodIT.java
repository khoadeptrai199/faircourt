package com.faircourt.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * Decision D-2: once the global budget is spent, an address with a successful login in the last 24 hours still signs
 * in. The budget is 20 here (not the default 100) so this test has its own gateway and budget, separate from
 * {@link GlobalLoginBudgetIT}.
 */
@TestPropertySource(
        properties = {
            "faircourt.rate-limit.failed-logins.limit=20",
            "faircourt.security.trusted-proxies=127.0.0.1/32,::1/128"
        })
class GlobalLoginBudgetKnownGoodIT extends BudgetTestBase {

    @Test
    void anAddressWithARecentSuccessStillSignsInWhenTheBudgetIsSpentAndANewAddressDoesNot() throws Exception {
        String knownGood = freshAddress();
        HttpResponse<String> first = loginFrom(knownGood, uniqueEmail(), StubService.ACCOUNT_PASSWORD);
        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        failLogins(20);

        HttpResponse<String> again = loginFrom(knownGood, uniqueEmail(), StubService.ACCOUNT_PASSWORD);
        HttpResponse<String> wrongFromKnownGood = loginFrom(knownGood, uniqueEmail(), "wrong");
        HttpResponse<String> newcomer = loginFrom(freshAddress(), uniqueEmail(), StubService.ACCOUNT_PASSWORD);

        assertThat(again.statusCode()).as(again.body()).isEqualTo(200);
        assertThat(again.headers().firstValue("Set-Cookie")).isPresent();
        assertThat(wrongFromKnownGood.statusCode()).isEqualTo(401);
        assertThat(newcomer.statusCode()).isEqualTo(429);
    }
}
