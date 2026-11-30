package com.faircourt.rating;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.testsupport.TestDatabase;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Match-fit feedback when playmatch-service does not listen at all: 503 and no row (AD-15). */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.clean-disabled=false")
class PlaymatchDownIT {

    @DynamicPropertySource
    static void playmatchIsDown(DynamicPropertyRegistry registry) {
        registry.add("faircourt.services.playmatch-url", PlaymatchDownIT::closedPortUrl);
    }

    private static String closedPortUrl() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return "http://127.0.0.1:" + socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Autowired
    Flyway flyway;

    @Autowired
    JdbcClient jdbc;

    @Value("${local.server.port}")
    int port;

    @BeforeEach
    void reset() {
        TestDatabase.reset(jdbc, flyway);
    }

    @Test
    void playmatchNotListeningGives503AndNoRow() throws Exception {
        String body = "{\"attendanceId\":\"" + UUID.randomUUID() + "\",\"matchId\":\"" + UUID.randomUUID()
                + "\",\"fit\":\"TOO_EASY\"}";

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(
                        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/internal/v1/games/"
                                        + UUID.randomUUID() + "/feedback"))
                                .header("Content-Type", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString(body))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).as(response.body()).isEqualTo(503);
        assertThat(response.body()).contains("\"code\":\"SERVICE_UNAVAILABLE\"");
        assertThat(jdbc.sql("SELECT count(*) FROM match_feedback")
                        .query(Long.class)
                        .single())
                .isZero();
    }
}
