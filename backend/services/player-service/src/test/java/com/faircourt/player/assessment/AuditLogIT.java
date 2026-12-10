package com.faircourt.player.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.testsupport.AuditCapture;
import com.faircourt.common.testsupport.TestDatabase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Audit line of the host skill assessment (Security baseline plan, TC-12 and TC-14 for this service). player-service
 * has no host check of its own (playmatch-service refuses a non-host before it calls here), so only the {@code OK}
 * outcome can be written here, and only after the observation is stored.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.clean-disabled=false")
class AuditLogIT {

    private static final String SECRET_NOTE = "left-handed smasher with a sore knee";
    private static final String DISPLAY_NAME = "Zorbulon Quimby";

    @Autowired
    Flyway flyway;

    @Autowired
    JdbcClient jdbc;

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private final UUID game = UUID.randomUUID();
    private final UUID reviewer = UUID.randomUUID();
    private AuditCapture capture;

    @BeforeEach
    void reset() {
        TestDatabase.reset(jdbc, flyway);
        capture = new AuditCapture();
    }

    @AfterEach
    void stopCapture() {
        capture.close();
    }

    private UUID profile() {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO player_profile (id, user_id, kind, display_name, current_band, band_status)"
                        + " VALUES (:id, NULL, 'GUEST', :name, 2, 'SELF_REPORTED')")
                .param("id", id)
                .param("name", DISPLAY_NAME)
                .update();
        return id;
    }

    private HttpResponse<String> post(UUID player, String body, String requestId) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/internal/v1/players/" + player + "/assessments"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (requestId != null) {
            request.header("X-Request-Id", requestId);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String body(String note) {
        return "{\"gameId\":\"" + game + "\",\"reviewerUserId\":\"" + reviewer
                + "\",\"band\":3,\"bandStatus\":\"OBSERVED\",\"note\":\"" + note + "\"}";
    }

    @Test
    void aStoredObservationWritesExactlyOneOkLineWithTheRequestIdOfThatCall() throws Exception {
        UUID player = profile();

        HttpResponse<String> response = post(player, body(SECRET_NOTE), "audit-req-sk");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(capture.lines())
                .containsExactly("action=SKILL_ASSESS actor=" + reviewer + " game=" + game + " target=" + player
                        + " outcome=OK requestId=audit-req-sk");
    }

    @Test
    void theLineHoldsNoNameNoteBandOrAddressAndARefusedCallWritesNoLine() throws Exception {
        UUID player = profile();

        post(player, body(SECRET_NOTE), null);
        HttpResponse<String> unknown = post(UUID.randomUUID(), body("x"), null);

        assertThat(unknown.statusCode()).isEqualTo(404);
        assertThat(capture.lines()).hasSize(1);
        assertThat(String.join("\n", capture.lines()))
                .doesNotContain(
                        SECRET_NOTE, DISPLAY_NAME, "Quimby", "@", "band=", "OBSERVED", "127.0.0.1", "localhost");
    }
}
