package com.faircourt.player.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.testsupport.JsonAllowlist;
import com.faircourt.common.testsupport.TestDatabase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@code POST /internal/v1/players/{playerId}/assessments} against PostgreSQL over real HTTP (Host skill assessment
 * plan, TC-01 to TC-05).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.clean-disabled=false")
class HostAssessmentIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Instant NOW = Instant.parse("2026-11-30T09:30:00Z");

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    Flyway flyway;

    @Autowired
    JdbcClient jdbc;

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private final UUID game = UUID.randomUUID();
    private final UUID reviewer = UUID.randomUUID();

    @BeforeEach
    void resetTestSchema() {
        TestDatabase.reset(jdbc, flyway);
    }

    private HttpResponse<String> post(String playerId, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/internal/v1/players/" + playerId + "/assessments"));
        if (body != null) {
            request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        } else {
            request.POST(HttpRequest.BodyPublishers.noBody());
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String body(Object band, Object status, String note) {
        StringBuilder out = new StringBuilder("{\"gameId\":\"")
                .append(game)
                .append("\",\"reviewerUserId\":\"")
                .append(reviewer)
                .append("\",\"band\":")
                .append(band)
                .append(",\"bandStatus\":")
                .append(status == null ? "null" : "\"" + status + "\"");
        if (note != null) {
            out.append(",\"note\":").append(JSON.writeValueAsString(note));
        }
        return out.append("}").toString();
    }

    private UUID profile(Integer band, String status) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
				INSERT INTO player_profile (id, user_id, kind, display_name, current_band, band_status)
				VALUES (:id, NULL, 'GUEST', 'Gue', :band, :status)""")
                .param("id", id)
                .param("band", band)
                .param("status", status)
                .update();
        return id;
    }

    private int assessments() {
        return jdbc.sql("SELECT count(*) FROM skill_assessment")
                .query(Integer.class)
                .single();
    }

    private Map<String, Object> profileRow(UUID id) {
        return jdbc.sql("SELECT current_band, band_status FROM player_profile WHERE id = :id")
                .param("id", id)
                .query()
                .singleRow();
    }

    // ---- TC-01 -----------------------------------------------------------------------------------------------

    @Test
    void anObservationIsStoredAsOneHostRowAndTheProfileHoldsTheNewLevel() throws Exception {
        UUID player = profile(2, "SELF_REPORTED");

        HttpResponse<String> response = post(player.toString(), body(3, "OBSERVED", "Good movement"));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        JsonAllowlist.assertOnlyFields(response.body(), "band", "bandStatus");
        JsonNode json = JSON.readTree(response.body());
        assertThat(json.get("band").asInt()).isEqualTo(3);
        assertThat(json.get("bandStatus").asString()).isEqualTo("OBSERVED");
        assertThat(assessments()).isEqualTo(1);
        Map<String, Object> row = jdbc.sql("""
				SELECT source, reviewer_user_id, game_id, band, note, answers, created_at
				FROM skill_assessment WHERE player_id = :id""").param("id", player).query().singleRow();
        assertThat(row.get("source")).isEqualTo("HOST");
        assertThat(row.get("reviewer_user_id")).isEqualTo(reviewer);
        assertThat(row.get("game_id")).isEqualTo(game);
        assertThat(((Number) row.get("band")).intValue()).isEqualTo(3);
        assertThat(row.get("note")).isEqualTo("Good movement");
        assertThat(row.get("answers")).isNull();
        assertThat(((java.sql.Timestamp) row.get("created_at")).toInstant()).isEqualTo(NOW);
        assertThat(((Number) profileRow(player).get("current_band")).intValue()).isEqualTo(3);
        assertThat(profileRow(player).get("band_status")).isEqualTo("OBSERVED");
    }

    // ---- TC-02 -----------------------------------------------------------------------------------------------

    @Test
    void anUnknownLevelGetsALevelAndAMissingNoteIsStoredAsNull() throws Exception {
        UUID player = profile(null, "SELF_REPORTED");

        HttpResponse<String> response = post(player.toString(), body(1, "CONFIRMED", null));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(((Number) profileRow(player).get("current_band")).intValue()).isEqualTo(1);
        assertThat(profileRow(player).get("band_status")).isEqualTo("CONFIRMED");
        assertThat(jdbc.sql("SELECT note FROM skill_assessment WHERE player_id = :id")
                        .param("id", player)
                        .query(String.class)
                        .optional())
                .isEmpty();
        assertThat(assessments()).isEqualTo(1);
    }

    // ---- TC-03 -----------------------------------------------------------------------------------------------

    @Test
    void twoAssessmentsKeepTwoRowsAndTheProfileHoldsTheLatestEvenWhenLower() throws Exception {
        UUID player = profile(2, "SELF_REPORTED");

        assertThat(post(player.toString(), body(3, "OBSERVED", null)).statusCode())
                .isEqualTo(201);
        assertThat(post(player.toString(), body(2, "CONFIRMED", null)).statusCode())
                .isEqualTo(201);

        assertThat(assessments()).isEqualTo(2);
        assertThat(((Number) profileRow(player).get("current_band")).intValue()).isEqualTo(2);
        assertThat(profileRow(player).get("band_status")).isEqualTo("CONFIRMED");
    }

    // ---- TC-04 -----------------------------------------------------------------------------------------------

    @Test
    void badBodiesAre400AndNothingIsWritten() throws Exception {
        UUID player = profile(2, "SELF_REPORTED");
        List<String> bodies = List.of(
                body(0, "OBSERVED", null),
                body(5, "OBSERVED", null),
                body("null", "OBSERVED", null),
                body(3, "SELF_REPORTED", null),
                body(3, "X", null),
                body(3, null, null),
                body(3, "OBSERVED", "x".repeat(301)),
                body(3, "OBSERVED", "bad\ttab"),
                "not json");

        for (String bad : bodies) {
            HttpResponse<String> response = post(player.toString(), bad);

            assertThat(response.statusCode()).as(bad + " -> " + response.body()).isEqualTo(400);
            assertThat(response.body()).contains("\"code\":\"VALIDATION_FAILED\"");
        }
        HttpResponse<String> noBody = post(player.toString(), null);

        assertThat(noBody.statusCode()).isEqualTo(400);
        assertThat(assessments()).isZero();
        assertThat(((Number) profileRow(player).get("current_band")).intValue()).isEqualTo(2);
        assertThat(profileRow(player).get("band_status")).isEqualTo("SELF_REPORTED");
    }

    @Test
    void aNoteOf300CharactersAfterTrimAndLineBreaksAreAccepted() throws Exception {
        UUID player = profile(2, "SELF_REPORTED");

        HttpResponse<String> response = post(player.toString(), body(3, "OBSERVED", "  " + "x".repeat(300) + "\n  "));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        HttpResponse<String> withBreak = post(player.toString(), body(3, "OBSERVED", "line one\r\nline two"));
        assertThat(withBreak.statusCode()).as(withBreak.body()).isEqualTo(201);
        assertThat(assessments()).isEqualTo(2);
    }

    // ---- TC-05 -----------------------------------------------------------------------------------------------

    @Test
    void anUnknownPlayerIs404AndNoRowIsInserted() throws Exception {
        HttpResponse<String> unknown = post(UUID.randomUUID().toString(), body(3, "OBSERVED", "n"));
        HttpResponse<String> malformed = post("not-a-uuid", body(3, "OBSERVED", "n"));

        assertThat(unknown.statusCode()).as(unknown.body()).isEqualTo(404);
        assertThat(unknown.body()).contains("\"code\":\"NOT_FOUND\"");
        assertThat(malformed.statusCode()).isEqualTo(404);
        assertThat(assessments()).isZero();
    }
}
