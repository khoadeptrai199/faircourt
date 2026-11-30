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
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The participant check for rating-service, {@code GET
 * /internal/v1/games/{gameId}/matches/{matchId}/participant?userId=|attendanceId=} (Match-fit feedback design section
 * 3.3; plan TC-11 and TC-12). Matches are made and moved through the real host routes with test identity tokens;
 * player-service is a JDK HTTP stub (levels and member lookup).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.clean-disabled=false")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class MatchParticipantIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String SECRET = System.getenv("INTERNAL_TOKEN_SECRET");
    private static final String SERVICE = "playmatch-service";
    private static final Instant T = Instant.parse("2026-11-27T12:30:00Z");
    private static final Instant BASE = Instant.parse("2026-11-27T10:00:00Z");

    static final class TestClock extends Clock {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return T;
        }
    }

    private static final TestClock CLOCK = new TestClock();

    @TestConfiguration
    static class ClockOverride {
        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }
    }

    /** userId to player id, for the member lookup. */
    private static final Map<String, UUID> MEMBERS = new ConcurrentHashMap<>();

    /** When true the player stub answers 500 to the member lookup; reset before each test. */
    private static volatile boolean playerFails;

    private static final HttpServer PLAYER = startPlayerStub();

    private static HttpServer startPlayerStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", MatchParticipantIT::answerPlayer);
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void answerPlayer(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        int status = 200;
        String body;
        if (playerFails && path.startsWith("/internal/v1/players/by-user/")) {
            status = 500;
            body = "{}";
        } else if (path.startsWith("/internal/v1/players/by-user/")) {
            UUID id = MEMBERS.get(path.substring("/internal/v1/players/by-user/".length()));
            if (id == null) {
                status = 404;
                body = "{\"code\":\"NOT_FOUND\",\"message\":\"Not found.\",\"requestId\":\"x\"}";
            } else {
                body = "{\"playerId\":\"" + id + "\"}";
            }
        } else {
            StringBuilder sb = new StringBuilder("{\"players\":[");
            boolean first = true;
            JsonNode ids = request.isEmpty() ? null : JSON.readTree(request).get("playerIds");
            if (ids != null) {
                for (JsonNode id : ids) {
                    sb.append(first ? "" : ",")
                            .append("{\"playerId\":\"")
                            .append(id.asString())
                            .append("\",\"kind\":\"MEMBER\",\"band\":2,\"bandStatus\":\"CONFIRMED\"}");
                    first = false;
                }
            }
            body = sb.append("]}").toString();
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @DynamicPropertySource
    static void playerServiceIsTheStub(DynamicPropertyRegistry registry) {
        registry.add(
                "faircourt.services.player-url",
                () -> "http://127.0.0.1:" + PLAYER.getAddress().getPort());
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
        MEMBERS.clear();
        playerFails = false;
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    private String token(String method, String path) {
        return new IdentityToken(SECRET, CLOCK).issue(host, SERVICE, method, path);
    }

    private HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header(IdentityTokenHeader.NAME, token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private UUID confirm(UUID game, int court, List<UUID> four) throws Exception {
        String path = "/api/v1/host/games/" + game + "/matches";
        String body = "{\"courtNo\":" + court + ",\"teams\":{\"A\":" + ids(four.subList(0, 2)) + ",\"B\":"
                + ids(four.subList(2, 4)) + "}}";
        HttpResponse<String> response = send("POST", path, token("POST", path), body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(JSON.readTree(response.body()).get("matchId").asString());
    }

    private void action(UUID match, String action) throws Exception {
        String path = "/api/v1/host/matches/" + match + "/" + action;
        HttpResponse<String> response = send("PATCH", path, token("PATCH", path), "");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    private static String ids(List<UUID> ids) {
        List<String> quoted = new ArrayList<>();
        for (UUID id : ids) {
            quoted.add("\"" + id + "\"");
        }
        return "[" + String.join(",", quoted) + "]";
    }

    private HttpResponse<String> participant(UUID game, UUID match, String query) throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/internal/v1/games/" + game
                                + "/matches/" + match + "/participant" + query))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private UUID insertGame() {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
						INSERT INTO game (id, public_code, host_user_id, title, venue, starts_at, ends_at, court_count, state,
						                  match_format, min_sets)
						VALUES (:id, :code, :host, 'Friday Badminton', 'Court House D7', :startsAt, :endsAt, 2, 'OPEN',
						        'DOUBLES', 6)""")
                .param("id", id)
                .param("code", id.toString().substring(0, 8).toUpperCase())
                .param("host", host)
                .param("startsAt", OffsetDateTime.ofInstant(BASE, ZoneOffset.UTC))
                .param("endsAt", OffsetDateTime.ofInstant(BASE.plusSeconds(7200), ZoneOffset.UTC))
                .update();
        return id;
    }

    private UUID attend(UUID game, UUID player) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
						INSERT INTO attendance (id, game_id, player_id, display_name, state, checked_in_at, available_since,
						                        matches_played)
						VALUES (:id, :game, :player, :name, 'READY', :checkedIn, :available, 0)""")
                .param("id", id)
                .param("game", game)
                .param("player", player)
                .param("name", "Zorbulon " + id.toString().substring(0, 4))
                .param("checkedIn", OffsetDateTime.ofInstant(BASE.minusSeconds(60), ZoneOffset.UTC))
                .param("available", OffsetDateTime.ofInstant(BASE.plusSeconds(300), ZoneOffset.UTC))
                .update();
        return id;
    }

    private List<UUID> ready(UUID game, int count) {
        List<UUID> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(attend(game, UUID.randomUUID()));
        }
        return list;
    }

    private static String answer(UUID attendance, String matchState) {
        return "{\"attendanceId\":\"" + attendance + "\",\"matchState\":\"" + matchState + "\"}";
    }

    // ---- tests -----------------------------------------------------------------------------------------------

    @Test
    void aGuestByAttendanceIdAndAMemberByUserIdAreParticipantsOfTheFinishedMatchWithTheirOwnAttendanceId()
            throws Exception {
        UUID game = insertGame();
        UUID memberUser = UUID.randomUUID();
        UUID memberPlayer = UUID.randomUUID();
        MEMBERS.put(memberUser.toString(), memberPlayer);
        UUID guest1 = attend(game, UUID.randomUUID());
        UUID guest2 = attend(game, UUID.randomUUID());
        UUID guest3 = attend(game, UUID.randomUUID());
        UUID member = attend(game, memberPlayer);
        UUID match = confirm(game, 1, List.of(guest1, guest2, guest3, member));
        action(match, "start");
        action(match, "finish");

        HttpResponse<String> asGuest = participant(game, match, "?attendanceId=" + guest1);
        HttpResponse<String> asMember = participant(game, match, "?userId=" + memberUser);

        assertThat(asGuest.statusCode()).as(asGuest.body()).isEqualTo(200);
        assertThat(asGuest.body()).isEqualTo(answer(guest1, "FINISHED"));
        JsonAllowlist.assertOnlyFields(asGuest.body(), "attendanceId", "matchState");
        assertThat(asGuest.headers().firstValue("Cache-Control"))
                .hasValueSatisfying(v -> assertThat(v).contains("no-store"));
        assertThat(asMember.statusCode()).as(asMember.body()).isEqualTo(200);
        assertThat(asMember.body()).isEqualTo(answer(member, "FINISHED"));
    }

    @Test
    void theAnswerCarriesTheMatchStateWhateverItIs() throws Exception {
        UUID game = insertGame();
        List<UUID> p = ready(game, 8);
        UUID planned = confirm(game, 1, p.subList(0, 4));
        UUID cancelled = confirm(game, 2, p.subList(4, 8));
        action(cancelled, "cancel");

        assertThat(participant(game, planned, "?attendanceId=" + p.get(0)).body())
                .isEqualTo(answer(p.get(0), "PLANNED"));
        action(planned, "start");
        assertThat(participant(game, planned, "?attendanceId=" + p.get(0)).body())
                .isEqualTo(answer(p.get(0), "ACTIVE"));
        assertThat(participant(game, cancelled, "?attendanceId=" + p.get(4)).body())
                .isEqualTo(answer(p.get(4), "CANCELLED"));
    }

    @Test
    void notAParticipantOfThatMatchOfThatGameIs404WithNoStateInTheBody() throws Exception {
        UUID game = insertGame();
        UUID otherGame = insertGame();
        UUID outsiderUser = UUID.randomUUID();
        UUID outsiderPlayer = UUID.randomUUID();
        MEMBERS.put(outsiderUser.toString(), outsiderPlayer);
        List<UUID> p = ready(game, 4);
        UUID outsider = attend(game, outsiderPlayer);
        UUID match = confirm(game, 1, p);
        action(match, "start");
        action(match, "finish");
        List<UUID> others = ready(otherGame, 4);
        UUID otherMatch = confirm(otherGame, 1, others);

        List<HttpResponse<String>> responses = List.of(
                // in the game but not in the match, by attendance and by user
                participant(game, match, "?attendanceId=" + outsider),
                participant(game, match, "?userId=" + outsiderUser),
                // a participant of the match asked through another game
                participant(otherGame, match, "?attendanceId=" + p.get(0)),
                // another game's match asked through this game
                participant(game, otherMatch, "?attendanceId=" + p.get(0)),
                // unknown match, unknown attendance, unknown user
                participant(game, UUID.randomUUID(), "?attendanceId=" + p.get(0)),
                participant(game, match, "?attendanceId=" + UUID.randomUUID()),
                participant(game, match, "?userId=" + UUID.randomUUID()),
                // malformed ids in the path
                http.send(
                        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/internal/v1/games/x/matches/"
                                        + match + "/participant?attendanceId=" + p.get(0)))
                                .GET()
                                .build(),
                        HttpResponse.BodyHandlers.ofString()));

        for (HttpResponse<String> response : responses) {
            assertThat(response.statusCode()).as(response.body()).isEqualTo(404);
            assertThat(response.body()).doesNotContain("matchState").doesNotContain("FINISHED");
        }
    }

    @Test
    void aMemberLookupThatPlayerServiceCannotAnswerIs503AndNotA404() throws Exception {
        UUID game = insertGame();
        UUID match = UUID.randomUUID();
        playerFails = true;

        HttpResponse<String> response = participant(game, match, "?userId=" + UUID.randomUUID());

        assertThat(response.statusCode()).as(response.body()).isEqualTo(503);
        assertThat(response.body()).contains("\"code\":\"SERVICE_UNAVAILABLE\"");
    }

    @Test
    void exactlyOneOfUserIdAndAttendanceIdIsRequiredAndMustBeAUuid() throws Exception {
        UUID game = insertGame();
        UUID match = UUID.randomUUID();
        UUID some = UUID.randomUUID();

        assertThat(participant(game, match, "").statusCode()).isEqualTo(400);
        assertThat(participant(game, match, "?userId=" + some + "&attendanceId=" + some)
                        .statusCode())
                .isEqualTo(400);
        assertThat(participant(game, match, "?attendanceId=x").statusCode()).isEqualTo(400);
        assertThat(participant(game, match, "?userId=x").statusCode()).isEqualTo(400);
    }
}
