package com.faircourt.rating;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * The real rating-service security chain (API foundation, AD-14; plan TC-16): health public; the two feedback routes
 * are open only for their own method; every other route, including {@code /api/**}, is 401 JSON; no session cookie is
 * ever created.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RatingServiceAccessIT {

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> send(String method, String path) throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void healthIsPublic() throws Exception {
        assertThat(send("GET", "/actuator/health").statusCode()).isEqualTo(200);
    }

    @Test
    void feedbackPostRouteIsInternalAndOpenForPostOnly() throws Exception {
        String path = "/internal/v1/games/" + UUID.randomUUID() + "/feedback";

        // Opened by Match-fit feedback. An empty JSON body is the route's own 400, never 401 from the security chain.
        assertThat(send("POST", path).statusCode()).isEqualTo(400);
        assertThat(send("GET", path).statusCode()).isEqualTo(401);
        assertThat(send("PUT", path).statusCode()).isEqualTo(401);
        assertThat(send("DELETE", path).statusCode()).isEqualTo(401);
        assertThat(send("POST", path + "/extra").statusCode()).isEqualTo(401);
        assertThat(send("POST", "/api/v1/games/" + UUID.randomUUID() + "/feedback")
                        .statusCode())
                .isEqualTo(401);
    }

    @Test
    void answeredRouteIsInternalAndOpenForGetOnly() throws Exception {
        String path = "/internal/v1/feedback/answered";

        // Without parameters the route's own 400, never 401 from the security chain.
        assertThat(send("GET", path).statusCode()).isEqualTo(400);
        assertThat(send("POST", path).statusCode()).isEqualTo(401);
        assertThat(send("PUT", path).statusCode()).isEqualTo(401);
        assertThat(send("DELETE", path).statusCode()).isEqualTo(401);
        assertThat(send("GET", path + "/extra").statusCode()).isEqualTo(401);
        assertThat(send("GET", "/api/v1/feedback/answered").statusCode()).isEqualTo(401);
    }

    @Test
    void routesNoFeatureOpenedAre401JsonWithoutASession() throws Exception {
        for (String path : new String[] {"/api/v1/anything", "/internal/v1/anything"}) {
            for (String method : new String[] {"GET", "POST"}) {
                HttpResponse<String> response = send(method, path);

                assertThat(response.statusCode()).as(method + " " + path).isEqualTo(401);
                assertThat(response.body()).contains("\"code\":\"UNAUTHENTICATED\"");
                assertThat(response.headers().allValues("Set-Cookie")).isEmpty();
            }
        }
    }
}
