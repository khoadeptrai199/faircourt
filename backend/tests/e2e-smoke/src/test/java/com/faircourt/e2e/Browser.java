package com.faircourt.e2e;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * One simulated browser for the end-to-end smoke test: its own cookie jar, the CSRF token from the gateway, and small
 * JSON helpers. It never prints bodies, cookies or passwords.
 */
final class Browser {

    static final String BASE_URL =
            System.getenv().getOrDefault("E2E_BASE_URL", "http://gateway:8080").replaceAll("/+$", "");
    static final JsonMapper JSON = JsonMapper.builder().build();

    /** Status and parsed body of one answer; {@code json} is null when the body is empty. */
    record Answer(int status, String body, JsonNode json) {}

    private final HttpClient client;
    private String csrfHeader;
    private String csrfToken;

    Browser() {
        CookieManager jar = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        this.client = HttpClient.newBuilder()
                .cookieHandler(jar)
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** Waits up to 60 s for the gateway to answer UP (a stack that has just restarted needs a few seconds). */
    static void waitForGateway() throws Exception {
        HttpClient plain =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        String last = "no answer";
        while (System.nanoTime() < deadline) {
            try {
                HttpResponse<String> response = plain.send(
                        HttpRequest.newBuilder(URI.create(BASE_URL + "/actuator/health"))
                                .timeout(Duration.ofSeconds(5))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200 && response.body().contains("\"UP\"")) {
                    return;
                }
                last = "HTTP " + response.statusCode();
            } catch (IOException e) {
                last = e.getClass().getSimpleName();
            }
            Thread.sleep(2000);
        }
        throw new IllegalStateException("Gateway at " + BASE_URL + " is not UP after 60 s (" + last + ")");
    }

    /** Bootstraps CSRF for this jar (GET /api/v1/auth/csrf) and keeps the token. */
    Browser csrf() throws Exception {
        Answer answer = get("/api/v1/auth/csrf");
        if (answer.status() != 200) {
            throw new IllegalStateException("CSRF bootstrap answered " + answer.status());
        }
        csrfHeader = answer.json().get("headerName").asString();
        csrfToken = answer.json().get("token").asString();
        return this;
    }

    /** Logs in with the given email and the demo password from the environment; refreshes the CSRF token after. */
    Browser login(String email) throws Exception {
        String password = System.getenv("DEMO_PASSWORD");
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("DEMO_PASSWORD is not set in the environment");
        }
        if (csrfToken == null) {
            csrf();
        }
        Answer answer = post(
                "/api/v1/auth/login",
                JSON.createObjectNode().put("email", email).put("password", password));
        if (answer.status() != 200) {
            throw new IllegalStateException("Login answered " + answer.status());
        }
        // The session id changes at login; ask for a token that belongs to the new session.
        return csrf();
    }

    /** Failure label with the status and the error code only; never a body (it may hold ids or names). */
    static String label(Answer answer) {
        String code = answer.json() != null && answer.json().has("code")
                ? answer.json().get("code").asString()
                : "-";
        return "HTTP " + answer.status() + " code=" + code;
    }

    Answer get(String path) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(BASE_URL + path)).GET());
    }

    Answer post(String path, JsonNode json) throws Exception {
        return write("POST", path, json);
    }

    Answer patch(String path, JsonNode json) throws Exception {
        return write("PATCH", path, json);
    }

    private Answer write(String method, String path, JsonNode json) throws Exception {
        String body = json == null ? "" : JSON.writeValueAsString(json);
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(BASE_URL + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (csrfToken != null) {
            builder.header(csrfHeader, csrfToken);
        }
        return send(builder);
    }

    private Answer send(HttpRequest.Builder builder) throws Exception {
        HttpResponse<String> response =
                client.send(builder.timeout(Duration.ofSeconds(15)).build(), HttpResponse.BodyHandlers.ofString());
        String body = response.body();
        JsonNode json = null;
        if (body != null && !body.isBlank()) {
            try {
                json = JSON.readTree(body);
            } catch (RuntimeException notJson) {
                json = null; // callers assert on the status; the body is never printed
            }
        }
        return new Answer(response.statusCode(), body, json);
    }
}
