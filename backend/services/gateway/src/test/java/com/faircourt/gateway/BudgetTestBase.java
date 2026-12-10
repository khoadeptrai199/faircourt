package com.faircourt.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;

/**
 * Helpers for the global failed-login budget tests: loopback is a trusted proxy in the subclasses, so a test acts as
 * different client addresses with {@code X-Forwarded-For}. Each subclass has its own settings and so its own gateway
 * and its own budget.
 */
abstract class BudgetTestBase extends LoginTestBase {

    private static int nextAddress = 1;

    /** A different /24 every time, so the known-good map (truncated addresses) never mixes two callers. */
    static synchronized String freshAddress() {
        int n = nextAddress++;
        return "10." + (n / 250 + 1) + "." + (n % 250 + 1) + ".7";
    }

    HttpResponse<String> loginFrom(String address, String email, String password) throws Exception {
        Map<String, String> headers = new HashMap<>(bootstrap());
        headers.put("X-Forwarded-For", address);
        HttpRequest.Builder request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(loginJson(email, password)));
        headers.forEach(request::header);
        return browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Fails {@code count} logins, each with a different email from a fresh address; every one answers 401. */
    void failLogins(int count) throws Exception {
        for (int i = 0; i < count; i++) {
            HttpResponse<String> response = loginFrom(freshAddress(), uniqueEmail(), "wrong");
            assertThat(response.statusCode()).as("failure " + i).isEqualTo(401);
        }
    }
}
