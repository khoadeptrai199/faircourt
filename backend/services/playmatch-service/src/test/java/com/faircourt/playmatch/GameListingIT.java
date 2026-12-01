package com.faircourt.playmatch;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.identity.IdentityToken;
import com.faircourt.common.identity.IdentityTokenHeader;
import com.faircourt.common.testsupport.JsonAllowlist;
import com.faircourt.common.testsupport.TestDatabase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@code PATCH /api/v1/host/games/{gameId}/listing} against PostgreSQL with a test identity token (Game list plan,
 * TC-16 to TC-18). Coordinates are test data only.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.clean-disabled=false")
class GameListingIT {

    private static final String SECRET = System.getenv("INTERNAL_TOKEN_SECRET");
    private static final String SERVICE = "playmatch-service";

    @Autowired
    Flyway flyway;

    @Autowired
    JdbcClient jdbc;

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private final UUID host = UUID.randomUUID();
    private UUID venue;

    @BeforeEach
    void reset() {
        TestDatabase.reset(jdbc, flyway);
        venue = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO venue (id, name, address, area, latitude, longitude)
                VALUES (:id, 'Venue One', '1 Test Street', 'District 1', 10.776, 106.700)""").param("id", venue).update();
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    private UUID insertGame(String code, String state, UUID venueId) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO game (id, public_code, host_user_id, title, venue, starts_at, ends_at, court_count, state,
                                  venue_id)
                VALUES (:id, :code, :host, 'Test game', 'Venue One', :startsAt, :endsAt, 2, :state, :venue)""")
                .param("id", id)
                .param("code", code)
                .param("host", host)
                .param("startsAt", OffsetDateTime.now(ZoneOffset.UTC).plus(Duration.ofHours(1)))
                .param("endsAt", OffsetDateTime.now(ZoneOffset.UTC).plus(Duration.ofHours(3)))
                .param("state", state)
                .param("venue", venueId)
                .update();
        return id;
    }

    private static String path(UUID gameId) {
        return "/api/v1/host/games/" + gameId + "/listing";
    }

    private static String token(UUID user, String method, String path) {
        return new IdentityToken(SECRET, Clock.systemUTC()).issue(user, SERVICE, method, path);
    }

    private HttpResponse<String> patch(String path, String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header(IdentityTokenHeader.NAME, token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> setListed(UUID gameId, UUID caller, boolean listed) throws Exception {
        String path = path(gameId);
        return patch(path, token(caller, "PATCH", path), "{\"listed\":" + listed + "}");
    }

    private HttpResponse<String> publicList() throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/public/games"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private boolean isListed(UUID gameId) {
        return jdbc.sql("SELECT listed FROM game WHERE id = :id")
                .param("id", gameId)
                .query(Boolean.class)
                .single();
    }

    // ---- TC-16 -----------------------------------------------------------------------------------------------

    @Test
    void theHostTurnsListingOnAndOffAndTheGameAppearsAndLeavesThePublicList() throws Exception {
        UUID game = insertGame("LISTME01", "OPEN", venue);

        HttpResponse<String> on = setListed(game, host, true);

        assertThat(on.statusCode()).as(on.body()).isEqualTo(200);
        assertThat(on.body()).isEqualTo("{\"listed\":true}");
        assertThat(on.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
        JsonAllowlist.assertOnlyFields(on.body(), "listed");
        assertThat(isListed(game)).isTrue();
        assertThat(publicList().body()).contains("LISTME01");

        HttpResponse<String> off = setListed(game, host, false);

        assertThat(off.statusCode()).as(off.body()).isEqualTo(200);
        assertThat(off.body()).isEqualTo("{\"listed\":false}");
        assertThat(isListed(game)).isFalse();
        assertThat(publicList().body()).doesNotContain("LISTME01");
    }

    // ---- TC-17 -----------------------------------------------------------------------------------------------

    @Test
    void anotherAccountIs403AndAGuestOrNoTokenIs401AndTheRowIsUnchanged() throws Exception {
        UUID game = insertGame("LISTME02", "OPEN", venue);
        String path = path(game);

        HttpResponse<String> other = setListed(game, UUID.randomUUID(), true);
        HttpResponse<String> noToken = patch(path, null, "{\"listed\":true}");
        HttpResponse<String> guestStyleToken = patch(path, "not-a-valid-token", "{\"listed\":true}");
        HttpResponse<String> wrongRouteToken =
                patch(path, token(host, "PATCH", "/api/v1/host/games/" + game + "/attendance/x"), "{\"listed\":true}");

        assertThat(other.statusCode()).isEqualTo(403);
        assertThat(other.body()).contains("\"code\":\"FORBIDDEN\"");
        assertThat(noToken.statusCode()).isEqualTo(401);
        assertThat(guestStyleToken.statusCode()).isEqualTo(401);
        assertThat(wrongRouteToken.statusCode()).isEqualTo(401);
        assertThat(isListed(game)).isFalse();
    }

    // ---- TC-18 -----------------------------------------------------------------------------------------------

    @Test
    void aClosedGameIs409AGameWithoutAListedVenueIs400AndAnUnknownGameIs404() throws Exception {
        UUID closed = insertGame("CLOSED02", "CLOSED", venue);
        UUID noVenue = insertGame("NOVENUE1", "OPEN", null);

        HttpResponse<String> closedAnswer = setListed(closed, host, true);
        HttpResponse<String> noVenueAnswer = setListed(noVenue, host, true);
        HttpResponse<String> unknown = setListed(UUID.randomUUID(), host, true);
        String badId = "/api/v1/host/games/not-a-uuid/listing";
        HttpResponse<String> malformed = patch(badId, token(host, "PATCH", badId), "{\"listed\":true}");

        assertThat(closedAnswer.statusCode()).as(closedAnswer.body()).isEqualTo(409);
        assertThat(closedAnswer.body()).contains("\"code\":\"STATE_CONFLICT\"");
        assertThat(isListed(closed)).isFalse();
        assertThat(noVenueAnswer.statusCode()).as(noVenueAnswer.body()).isEqualTo(400);
        assertThat(noVenueAnswer.body()).contains("\"code\":\"VALIDATION_FAILED\"");
        assertThat(isListed(noVenue)).isFalse();
        assertThat(unknown.statusCode()).isEqualTo(404);
        assertThat(malformed.statusCode()).isEqualTo(404);
    }

    @Test
    void turningListingOnAtAnInactiveVenueIs400AndTurningItOffStillWorks() throws Exception {
        UUID game = insertGame("INACT002", "OPEN", venue);
        jdbc.sql("UPDATE venue SET active = false WHERE id = :id")
                .param("id", venue)
                .update();

        HttpResponse<String> on = setListed(game, host, true);

        assertThat(on.statusCode()).as(on.body()).isEqualTo(400);
        assertThat(on.body()).contains("\"code\":\"VALIDATION_FAILED\"");
        assertThat(isListed(game)).isFalse();

        jdbc.sql("UPDATE game SET listed = true WHERE id = :id")
                .param("id", game)
                .update();

        HttpResponse<String> off = setListed(game, host, false);

        assertThat(off.statusCode()).as(off.body()).isEqualTo(200);
        assertThat(isListed(game)).isFalse();
    }

    @Test
    void aBodyWithoutListedOrNotJsonIs400AndChangesNothing() throws Exception {
        UUID game = insertGame("LISTME03", "OPEN", venue);
        String path = path(game);

        HttpResponse<String> missing = patch(path, token(host, "PATCH", path), "{}");
        HttpResponse<String> notJson = patch(path, token(host, "PATCH", path), "listed");

        assertThat(missing.statusCode()).isEqualTo(400);
        assertThat(notJson.statusCode()).isEqualTo(400);
        assertThat(isListed(game)).isFalse();
    }
}
