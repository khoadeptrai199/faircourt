package com.faircourt.playmatch;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.identity.IdentityToken;
import com.faircourt.common.identity.IdentityTokenHeader;
import com.faircourt.common.testsupport.JsonAllowlist;
import com.faircourt.common.testsupport.TestDatabase;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@code POST /api/v1/host/games/{gameId}/assessments} against PostgreSQL with a test identity token (Host skill
 * assessment plan, TC-06 to TC-11, TC-14). player-service is a JDK HTTP stub that records every call.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.flyway.clean-disabled=false", "faircourt.services.read-timeout=1s"})
class HostAssessmentIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String SECRET = System.getenv("INTERNAL_TOKEN_SECRET");
    private static final String SERVICE = "playmatch-service";
    private static final Instant T0 = Instant.parse("2026-11-30T10:00:00Z");

    private record Call(String method, String path, String body) {}

    /** Stand-in for player-service: records calls and answers as set by the test. */
    private static final class PlayerStub {
        final HttpServer server;
        final List<Call> calls = new CopyOnWriteArrayList<>();
        volatile int status = 201;
        volatile String answer = "{\"band\":4,\"bandStatus\":\"CONFIRMED\"}";
        volatile boolean drop;

        PlayerStub() {
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            server.createContext("/", this::handle);
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
        }

        String url() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        void reset() {
            calls.clear();
            status = 201;
            answer = "{\"band\":4,\"bandStatus\":\"CONFIRMED\"}";
            drop = false;
        }

        private void handle(HttpExchange exchange) throws IOException {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            calls.add(new Call(
                    exchange.getRequestMethod(), exchange.getRequestURI().getPath(), body));
            if (drop) {
                exchange.close();
                return;
            }
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        }
    }

    private static final PlayerStub PLAYER = new PlayerStub();

    @DynamicPropertySource
    static void playerServiceIsTheStub(DynamicPropertyRegistry registry) {
        registry.add("faircourt.services.player-url", PLAYER::url);
    }

    @Autowired
    Flyway flyway;

    @Autowired
    JdbcClient jdbc;

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private final UUID host = UUID.randomUUID();

    @BeforeEach
    void reset() {
        TestDatabase.reset(jdbc, flyway);
        PLAYER.reset();
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    private static String path(UUID game) {
        return "/api/v1/host/games/" + game + "/assessments";
    }

    private static String token(UUID user, String method, String path) {
        return new IdentityToken(SECRET, Clock.systemUTC()).issue(user, SERVICE, method, path);
    }

    private HttpResponse<String> post(String path, String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header(IdentityTokenHeader.NAME, token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String body(UUID attendance, Object band, String status, String note) {
        return "{\"attendanceId\":" + (attendance == null ? "null" : "\"" + attendance + "\"") + ",\"band\":" + band
                + ",\"bandStatus\":" + (status == null ? "null" : "\"" + status + "\"")
                + (note == null ? "" : ",\"note\":" + JSON.writeValueAsString(note)) + "}";
    }

    private HttpResponse<String> hostAssesses(UUID game, String body) throws Exception {
        return post(path(game), token(host, "POST", path(game)), body);
    }

    private UUID insertGame(String state, String format) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
				INSERT INTO game (id, public_code, host_user_id, title, venue, starts_at, ends_at, court_count, state,
				                  match_format)
				VALUES (:id, :code, :host, 'Friday Badminton', 'Court House D7', :startsAt, :endsAt, 2, :state, :format)""")
                .param("id", id)
                .param("code", id.toString().substring(0, 8).toUpperCase())
                .param("host", host)
                .param("startsAt", OffsetDateTime.ofInstant(T0, ZoneOffset.UTC))
                .param("endsAt", OffsetDateTime.ofInstant(T0.plusSeconds(7200), ZoneOffset.UTC))
                .param("state", state)
                .param("format", format)
                .update();
        return id;
    }

    private UUID attend(UUID game, UUID player, String state) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
				INSERT INTO attendance (id, game_id, player_id, display_name, state, checked_in_at, available_since)
				VALUES (:id, :game, :player, 'Some Player', :state, :checkedIn, :available)""")
                .param("id", id)
                .param("game", game)
                .param("player", player)
                .param("state", state)
                .param("checkedIn", OffsetDateTime.ofInstant(T0.minusSeconds(600), ZoneOffset.UTC))
                .param("available", OffsetDateTime.ofInstant(T0, ZoneOffset.UTC))
                .update();
        return id;
    }

    private long fingerprint() {
        return jdbc.sql("""
						SELECT (SELECT count(*) FROM game) + (SELECT count(*) FROM attendance)
						     + (SELECT count(*) FROM play_match) + (SELECT count(*) FROM match_player)
						     + (SELECT COALESCE(sum(matches_played), 0) FROM attendance)""").query(Long.class).single();
    }

    private static String errorCode(HttpResponse<String> response) {
        return JSON.readTree(response.body()).get("code").asString();
    }

    // ---- TC-06 -----------------------------------------------------------------------------------------------

    @Test
    void theHostSetsALevelAndPlayerServiceGetsOneCallWithTheResolvedHost() throws Exception {
        UUID game = insertGame("OPEN", "DOUBLES");
        UUID player = UUID.randomUUID();
        UUID attendance = attend(game, player, "READY");
        long before = fingerprint();

        HttpResponse<String> response = hostAssesses(game, body(attendance, 4, "CONFIRMED", "Strong smash"));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        JsonAllowlist.assertOnlyFields(response.body(), "attendanceId", "band", "bandStatus");
        JsonNode json = JSON.readTree(response.body());
        assertThat(json.get("attendanceId").asString()).isEqualTo(attendance.toString());
        assertThat(json.get("band").asInt()).isEqualTo(4);
        assertThat(json.get("bandStatus").asString()).isEqualTo("CONFIRMED");
        assertThat(PLAYER.calls).hasSize(1);
        Call call = PLAYER.calls.getFirst();
        assertThat(call.method()).isEqualTo("POST");
        assertThat(call.path()).isEqualTo("/internal/v1/players/" + player + "/assessments");
        JsonNode sent = JSON.readTree(call.body());
        assertThat(sent.get("gameId").asString()).isEqualTo(game.toString());
        assertThat(sent.get("reviewerUserId").asString()).isEqualTo(host.toString());
        assertThat(sent.get("band").asInt()).isEqualTo(4);
        assertThat(sent.get("bandStatus").asString()).isEqualTo("CONFIRMED");
        assertThat(sent.get("note").asString()).isEqualTo("Strong smash");
        assertThat(fingerprint()).isEqualTo(before);
    }

    @Test
    void aSinglesGameAndATrimmedOrEmptyNoteWork() throws Exception {
        UUID game = insertGame("OPEN", "SINGLES");
        UUID attendance = attend(game, UUID.randomUUID(), "READY");

        HttpResponse<String> trimmed = hostAssesses(game, body(attendance, 2, "OBSERVED", "  steady  "));
        HttpResponse<String> blank = hostAssesses(game, body(attendance, 2, "OBSERVED", "   "));

        assertThat(trimmed.statusCode()).as(trimmed.body()).isEqualTo(201);
        assertThat(blank.statusCode()).as(blank.body()).isEqualTo(201);
        assertThat(JSON.readTree(PLAYER.calls.get(0).body()).get("note").asString())
                .isEqualTo("steady");
        assertThat(JSON.readTree(PLAYER.calls.get(1).body()).get("note").isNull())
                .isTrue();
    }

    // ---- TC-07 -----------------------------------------------------------------------------------------------

    @Test
    void everyStateExceptLeftCanBeAssessed() throws Exception {
        UUID game = insertGame("OPEN", "DOUBLES");

        for (String state : new String[] {"PENDING", "READY", "RESTING", "ASSIGNED", "PLAYING"}) {
            UUID attendance = attend(game, UUID.randomUUID(), state);

            HttpResponse<String> response = hostAssesses(game, body(attendance, 3, "OBSERVED", null));

            assertThat(response.statusCode())
                    .as(state + " -> " + response.body())
                    .isEqualTo(201);
        }
        assertThat(PLAYER.calls).hasSize(5);
    }

    // ---- TC-08 -----------------------------------------------------------------------------------------------

    @Test
    void otherAccountsMissingTokensAndForeignOrUnknownIdsAreRefusedWithoutCallingPlayerService() throws Exception {
        UUID game = insertGame("OPEN", "DOUBLES");
        UUID other = insertGame("OPEN", "DOUBLES");
        UUID attendance = attend(game, UUID.randomUUID(), "READY");
        UUID inOther = attend(other, UUID.randomUUID(), "READY");
        String valid = body(attendance, 3, "OBSERVED", null);

        HttpResponse<String> stranger = post(path(game), token(UUID.randomUUID(), "POST", path(game)), valid);
        HttpResponse<String> anonymous = post(path(game), null, valid);
        HttpResponse<String> foreignAttendance = hostAssesses(game, body(inOther, 3, "OBSERVED", null));
        HttpResponse<String> unknownAttendance = hostAssesses(game, body(UUID.randomUUID(), 3, "OBSERVED", null));
        String unknownPath = path(UUID.randomUUID());
        HttpResponse<String> unknownGame = post(unknownPath, token(host, "POST", unknownPath), valid);
        String malformed = "/api/v1/host/games/not-a-uuid/assessments";
        HttpResponse<String> malformedGame = post(malformed, token(host, "POST", malformed), valid);
        HttpResponse<String> replayedToken = post(path(game), token(host, "GET", path(game)), valid);

        assertThat(stranger.statusCode()).isEqualTo(403);
        assertThat(errorCode(stranger)).isEqualTo("FORBIDDEN");
        assertThat(anonymous.statusCode()).isEqualTo(401);
        assertThat(foreignAttendance.statusCode()).isEqualTo(404);
        assertThat(unknownAttendance.statusCode()).isEqualTo(404);
        assertThat(unknownGame.statusCode()).isEqualTo(404);
        assertThat(malformedGame.statusCode()).isEqualTo(404);
        assertThat(replayedToken.statusCode()).isEqualTo(401);
        assertThat(PLAYER.calls).isEmpty();
    }

    // ---- TC-09 -----------------------------------------------------------------------------------------------

    @Test
    void invalidBodiesAre400WithoutCallingPlayerService() throws Exception {
        UUID game = insertGame("OPEN", "DOUBLES");
        UUID attendance = attend(game, UUID.randomUUID(), "READY");

        for (String bad : new String[] {
            body(attendance, 0, "OBSERVED", null),
            body(attendance, 5, "OBSERVED", null),
            body(attendance, "null", "OBSERVED", null),
            body(attendance, 3, "SELF_REPORTED", null),
            body(attendance, 3, "X", null),
            body(attendance, 3, null, null),
            body(null, 3, "OBSERVED", null),
            body(attendance, 3, "OBSERVED", "x".repeat(301)),
            body(attendance, 3, "OBSERVED", "bad\ttab"),
            "{}",
            "not json"
        }) {
            HttpResponse<String> response = hostAssesses(game, bad);

            assertThat(response.statusCode()).as(bad + " -> " + response.body()).isEqualTo(400);
            assertThat(errorCode(response)).isEqualTo("VALIDATION_FAILED");
        }
        assertThat(PLAYER.calls).isEmpty();
    }

    // ---- TC-10 -----------------------------------------------------------------------------------------------

    @Test
    void aLeftPlayerAndAClosedGameAre409WithoutCallingPlayerService() throws Exception {
        UUID open = insertGame("OPEN", "DOUBLES");
        UUID left = attend(open, UUID.randomUUID(), "LEFT");
        UUID closed = insertGame("CLOSED", "DOUBLES");
        UUID inClosed = attend(closed, UUID.randomUUID(), "READY");
        long before = fingerprint();

        HttpResponse<String> leftResponse = hostAssesses(open, body(left, 3, "OBSERVED", null));
        HttpResponse<String> closedResponse = hostAssesses(closed, body(inClosed, 3, "OBSERVED", null));

        assertThat(leftResponse.statusCode()).as(leftResponse.body()).isEqualTo(409);
        assertThat(errorCode(leftResponse)).isEqualTo("STATE_CONFLICT");
        assertThat(closedResponse.statusCode()).as(closedResponse.body()).isEqualTo(409);
        assertThat(errorCode(closedResponse)).isEqualTo("STATE_CONFLICT");
        assertThat(PLAYER.calls).isEmpty();
        assertThat(fingerprint()).isEqualTo(before);
    }

    // ---- TC-11 -----------------------------------------------------------------------------------------------

    @Test
    void playerServiceFailuresMapToNotFoundOrServiceUnavailableWithExactlyOneCall() throws Exception {
        UUID game = insertGame("OPEN", "DOUBLES");
        UUID attendance = attend(game, UUID.randomUUID(), "READY");
        String valid = body(attendance, 3, "OBSERVED", null);

        PLAYER.status = 404;
        PLAYER.answer = "{\"code\":\"NOT_FOUND\"}";
        HttpResponse<String> notFound = hostAssesses(game, valid);
        assertThat(notFound.statusCode()).as(notFound.body()).isEqualTo(404);
        assertThat(PLAYER.calls).hasSize(1);

        PLAYER.calls.clear();
        PLAYER.status = 500;
        PLAYER.answer = "{}";
        HttpResponse<String> error = hostAssesses(game, valid);
        assertThat(error.statusCode()).as(error.body()).isEqualTo(503);
        assertThat(errorCode(error)).isEqualTo("SERVICE_UNAVAILABLE");
        assertThat(PLAYER.calls).hasSize(1);

        PLAYER.calls.clear();
        PLAYER.status = 201;
        PLAYER.answer = "not json at all";
        HttpResponse<String> unreadable = hostAssesses(game, valid);
        assertThat(unreadable.statusCode()).as(unreadable.body()).isEqualTo(503);
        assertThat(PLAYER.calls).hasSize(1);

        PLAYER.calls.clear();
        PLAYER.answer = "{}";
        HttpResponse<String> empty = hostAssesses(game, valid);
        assertThat(empty.statusCode()).as(empty.body()).isEqualTo(503);
        assertThat(PLAYER.calls).hasSize(1);

        PLAYER.calls.clear();
        PLAYER.drop = true;
        HttpResponse<String> dropped = hostAssesses(game, valid);
        assertThat(dropped.statusCode()).as(dropped.body()).isEqualTo(503);
        assertThat(PLAYER.calls).hasSize(1);
    }

    // ---- TC-14 -----------------------------------------------------------------------------------------------

    @Test
    void afterAnAssessmentThePublicPageAndTheOwnAssignmentCarryNoLevelStatusOrNote() throws Exception {
        UUID game = insertGame("OPEN", "DOUBLES");
        UUID attendance = attend(game, UUID.randomUUID(), "READY");
        String code = jdbc.sql("SELECT public_code FROM game WHERE id = :id")
                .param("id", game)
                .query(String.class)
                .single();

        assertThat(hostAssesses(game, body(attendance, 4, "CONFIRMED", "Private remark"))
                        .statusCode())
                .isEqualTo(201);
        HttpResponse<String> publicPage = http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/public/games/" + code))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        HttpResponse<String> mine = http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/internal/v1/games/" + game
                                + "/my-attendance?attendanceId=" + attendance))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(publicPage.statusCode()).as(publicPage.body()).isEqualTo(200);
        assertThat(mine.statusCode()).as(mine.body()).isEqualTo(200);
        for (HttpResponse<String> response : List.of(publicPage, mine)) {
            Set<String> fields = JsonAllowlist.fieldPaths(response.body());
            assertThat(fields).noneMatch(f -> f.contains("band") || f.contains("Band") || f.contains("note"));
            assertThat(response.body()).doesNotContain("Private remark");
        }
    }
}
