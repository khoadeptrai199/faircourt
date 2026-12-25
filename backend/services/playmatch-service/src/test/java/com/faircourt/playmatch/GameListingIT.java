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
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@code PATCH /api/v1/host/games/{gameId}/listing} against PostgreSQL with a test identity token (Game visibility
 * plan, TC-19 to TC-22). Coordinates are test data only.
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
        return insertGame(code, state, venueId, "LINK_ONLY");
    }

    private UUID insertGame(String code, String state, UUID venueId, String visibility) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO game (id, public_code, host_user_id, title, venue, starts_at, ends_at, court_count, state,
                                  venue_id, visibility)
                VALUES (:id, :code, :host, 'Test game', 'Venue One', :startsAt, :endsAt, 2, :state, :venue,
                        :visibility)""")
                .param("id", id)
                .param("code", code)
                .param("host", host)
                .param("startsAt", OffsetDateTime.now(ZoneOffset.UTC).plus(Duration.ofHours(1)))
                .param("endsAt", OffsetDateTime.now(ZoneOffset.UTC).plus(Duration.ofHours(3)))
                .param("state", state)
                .param("venue", venueId)
                .param("visibility", visibility)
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

    private HttpResponse<String> setVisibility(UUID gameId, UUID caller, String visibility) throws Exception {
        String path = path(gameId);
        return patch(path, token(caller, "PATCH", path), "{\"visibility\":\"" + visibility + "\"}");
    }

    private HttpResponse<String> publicList() throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/public/games"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private String visibilityOf(UUID gameId) {
        return jdbc.sql("SELECT visibility FROM game WHERE id = :id")
                .param("id", gameId)
                .query(String.class)
                .single();
    }

    private Map<String, Object> rowOf(UUID gameId) {
        return jdbc.sql("SELECT * FROM game WHERE id = :id")
                .param("id", gameId)
                .query()
                .singleRow();
    }

    private long gameCount() {
        return jdbc.sql("SELECT count(*) FROM game").query(Long.class).single();
    }

    // ---- TC-19 -----------------------------------------------------------------------------------------------

    @Test
    void theHostMovesAnOpenGameBetweenAllThreeLevelsInAnyDirectionAndTheSameLevelAgainChangesNothing()
            throws Exception {
        UUID game = insertGame("LISTME01", "OPEN", venue);

        for (String level : new String[] {"SIGNED_IN", "EVERYONE", "LINK_ONLY", "EVERYONE", "SIGNED_IN"}) {
            HttpResponse<String> answer = setVisibility(game, host, level);

            assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
            assertThat(answer.body()).isEqualTo("{\"visibility\":\"" + level + "\"}");
            assertThat(answer.headers().firstValue("Cache-Control").orElseThrow())
                    .contains("no-store");
            JsonAllowlist.assertOnlyFields(answer.body(), "visibility");
            assertThat(visibilityOf(game)).isEqualTo(level);
        }
        Map<String, Object> before = rowOf(game);

        HttpResponse<String> again = setVisibility(game, host, "SIGNED_IN");

        assertThat(again.statusCode()).as(again.body()).isEqualTo(200);
        assertThat(again.body()).isEqualTo("{\"visibility\":\"SIGNED_IN\"}");
        assertThat(rowOf(game)).isEqualTo(before);
    }

    // ---- TC-20 -----------------------------------------------------------------------------------------------

    @Test
    void anotherAccountIs403AndNoTokenOrABadOrWrongBoundTokenIs401AndTheRowIsUnchanged() throws Exception {
        UUID game = insertGame("LISTME02", "OPEN", venue);
        String path = path(game);
        String body = "{\"visibility\":\"EVERYONE\"}";
        Map<String, Object> before = rowOf(game);

        HttpResponse<String> other = setVisibility(game, UUID.randomUUID(), "EVERYONE");
        assertThat(rowOf(game)).isEqualTo(before);
        HttpResponse<String> noToken = patch(path, null, body);
        assertThat(rowOf(game)).isEqualTo(before);
        HttpResponse<String> guestStyleToken = patch(path, "not-a-valid-token", body);
        assertThat(rowOf(game)).isEqualTo(before);
        HttpResponse<String> wrongPathToken =
                patch(path, token(host, "PATCH", "/api/v1/host/games/" + game + "/attendance/x"), body);
        assertThat(rowOf(game)).isEqualTo(before);
        HttpResponse<String> wrongMethodToken = patch(path, token(host, "GET", path), body);

        assertThat(other.statusCode()).isEqualTo(403);
        assertThat(other.body()).contains("\"code\":\"FORBIDDEN\"");
        assertThat(noToken.statusCode()).isEqualTo(401);
        assertThat(guestStyleToken.statusCode()).isEqualTo(401);
        assertThat(wrongPathToken.statusCode()).isEqualTo(401);
        assertThat(wrongMethodToken.statusCode()).isEqualTo(401);
        assertThat(rowOf(game)).isEqualTo(before);
    }

    // ---- TC-21 -----------------------------------------------------------------------------------------------

    @Test
    void aClosedGameIs409ForEveryLevelAndTheRowAndTheRowCountAreUnchanged() throws Exception {
        UUID closed = insertGame("CLOSED02", "CLOSED", venue, "SIGNED_IN");
        Map<String, Object> before = rowOf(closed);
        long games = gameCount();

        for (String level : new String[] {"LINK_ONLY", "SIGNED_IN", "EVERYONE"}) {
            HttpResponse<String> answer = setVisibility(closed, host, level);

            assertThat(answer.statusCode()).as(answer.body()).isEqualTo(409);
            assertThat(answer.body()).contains("\"code\":\"STATE_CONFLICT\"");
            assertThat(rowOf(closed)).isEqualTo(before);
            assertThat(gameCount()).isEqualTo(games);
        }
    }

    // ---- TC-22 -----------------------------------------------------------------------------------------------

    @Test
    void aGameWithoutAVenueFromTheListAcceptsOnlyLinkOnlyAndTheOtherLevelsAre400() throws Exception {
        UUID noVenue = insertGame("NOVENUE1", "OPEN", null);

        HttpResponse<String> signedIn = setVisibility(noVenue, host, "SIGNED_IN");
        HttpResponse<String> everyone = setVisibility(noVenue, host, "EVERYONE");
        HttpResponse<String> linkOnly = setVisibility(noVenue, host, "LINK_ONLY");

        assertThat(signedIn.statusCode()).as(signedIn.body()).isEqualTo(400);
        assertThat(signedIn.body()).contains("\"code\":\"VALIDATION_FAILED\"");
        assertThat(everyone.statusCode()).as(everyone.body()).isEqualTo(400);
        assertThat(linkOnly.statusCode()).as(linkOnly.body()).isEqualTo(200);
        assertThat(visibilityOf(noVenue)).isEqualTo("LINK_ONLY");
    }

    @Test
    void atAnInactiveVenueTheShownLevelsAre400AndMovingDownToLinkOnlyStillWorks() throws Exception {
        UUID game = insertGame("INACT002", "OPEN", venue);
        jdbc.sql("UPDATE venue SET active = false WHERE id = :id")
                .param("id", venue)
                .update();

        HttpResponse<String> up = setVisibility(game, host, "SIGNED_IN");

        assertThat(up.statusCode()).as(up.body()).isEqualTo(400);
        assertThat(up.body()).contains("\"code\":\"VALIDATION_FAILED\"");
        assertThat(visibilityOf(game)).isEqualTo("LINK_ONLY");

        jdbc.sql("UPDATE game SET visibility = 'EVERYONE' WHERE id = :id")
                .param("id", game)
                .update();

        HttpResponse<String> down = setVisibility(game, host, "LINK_ONLY");

        assertThat(down.statusCode()).as(down.body()).isEqualTo(200);
        assertThat(visibilityOf(game)).isEqualTo("LINK_ONLY");
    }

    @Test
    void aBodyWithoutAValidLevelOrNotJsonIs400AndChangesNothing() throws Exception {
        UUID game = insertGame("LISTME03", "OPEN", venue, "SIGNED_IN");
        String path = path(game);
        Map<String, Object> before = rowOf(game);

        for (String body : new String[] {
            "{}", "{\"visibility\":null}", "{\"visibility\":\"PUBLIC\"}", "{\"listed\":true}", "visibility"
        }) {
            HttpResponse<String> answer = patch(path, token(host, "PATCH", path), body);

            assertThat(answer.statusCode()).as(body).isEqualTo(400);
            assertThat(answer.body()).as(body).contains("\"code\":\"VALIDATION_FAILED\"");
            assertThat(rowOf(game)).as(body).isEqualTo(before);
        }
    }

    @Test
    void anUnknownOrMalformedGameIdIs404() throws Exception {
        HttpResponse<String> unknown = setVisibility(UUID.randomUUID(), host, "EVERYONE");
        String badId = "/api/v1/host/games/not-a-uuid/listing";
        HttpResponse<String> malformed = patch(badId, token(host, "PATCH", badId), "{\"visibility\":\"EVERYONE\"}");

        assertThat(unknown.statusCode()).isEqualTo(404);
        assertThat(malformed.statusCode()).isEqualTo(404);
    }

    @Test
    void aLevelChangeShowsTheGameInTheRightPublicListOnly() throws Exception {
        UUID game = insertGame("LISTME04", "OPEN", venue);

        assertThat(setVisibility(game, host, "EVERYONE").statusCode()).isEqualTo(200);
        assertThat(publicList().body()).contains("LISTME04");

        assertThat(setVisibility(game, host, "SIGNED_IN").statusCode()).isEqualTo(200);
        assertThat(publicList().body()).doesNotContain("LISTME04");

        assertThat(setVisibility(game, host, "LINK_ONLY").statusCode()).isEqualTo(200);
        assertThat(publicList().body()).doesNotContain("LISTME04");
    }
}
