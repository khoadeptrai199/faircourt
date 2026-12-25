package com.faircourt.playmatch;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.identity.IdentityToken;
import com.faircourt.common.identity.IdentityTokenHeader;
import com.faircourt.common.testsupport.AuditCapture;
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
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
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
 * Audit lines of the host mutations (Security baseline plan, TC-12, TC-13, TC-14): every call goes through the real
 * route with a test identity token, and the {@code audit} logger output is captured in the test. player-service is a
 * JDK HTTP stub.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.clean-disabled=false")
class AuditLogIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String SECRET = System.getenv("INTERNAL_TOKEN_SECRET");
    private static final String SERVICE = "playmatch-service";
    private static final Instant BASE = Instant.parse("2026-11-27T10:00:00Z");
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final String LINE_PATTERN = "action=[A-Z_]+ actor=" + UUID_PATTERN + " game=(" + UUID_PATTERN
            + "|-) target=(" + UUID_PATTERN + "|-) outcome=(OK|DENIED|CONFLICT) requestId=[A-Za-z0-9-]{1,64}";
    private static final String SECRET_NOTE = "left-handed smasher with a sore knee";

    /** Stand-in for player-service: a level for every requested player, and a stored observation. */
    private static final HttpServer PLAYER = startPlayerStub();

    private static HttpServer startPlayerStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", AuditLogIT::answerPlayer);
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void answerPlayer(HttpExchange exchange) throws IOException {
        String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        int status = 200;
        String answer;
        if (exchange.getRequestURI().getPath().endsWith("/assessments")) {
            status = 201;
            answer = "{\"band\":3,\"bandStatus\":\"OBSERVED\"}";
        } else {
            StringBuilder body = new StringBuilder("{\"players\":[");
            boolean first = true;
            for (JsonNode id : JSON.readTree(request).get("playerIds")) {
                body.append(first ? "" : ",")
                        .append("{\"playerId\":\"")
                        .append(id.asString())
                        .append("\",\"kind\":\"MEMBER\",\"band\":2,\"bandStatus\":\"CONFIRMED\"}");
                first = false;
            }
            answer = body.append("]}").toString();
        }
        byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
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
    private final UUID intruder = UUID.randomUUID();
    private final List<String> issuedTokens = new ArrayList<>();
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

    // ---- helpers ---------------------------------------------------------------------------------------------

    private HttpResponse<String> call(UUID caller, String method, String path, String body, String requestId)
            throws Exception {
        String token = new IdentityToken(SECRET, Clock.systemUTC()).issue(caller, SERVICE, method, path);
        issuedTokens.add(token);
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header(IdentityTokenHeader.NAME, token)
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (requestId != null) {
            request.header("X-Request-Id", requestId);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> call(UUID caller, String method, String path, String body) throws Exception {
        return call(caller, method, path, body, null);
    }

    private UUID insertGame() {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO game (id, public_code, host_user_id, title, venue, starts_at, ends_at, court_count,"
                        + " state, match_format, min_sets)"
                        + " VALUES (:id, :code, :host, 'Friday Badminton', 'Court House D7', :startsAt, :endsAt, 2,"
                        + " 'OPEN', 'DOUBLES', 6)")
                .param("id", id)
                .param("code", id.toString().substring(0, 8).toUpperCase())
                .param("host", host)
                .param("startsAt", OffsetDateTime.ofInstant(BASE, ZoneOffset.UTC))
                .param("endsAt", OffsetDateTime.ofInstant(BASE.plusSeconds(7200), ZoneOffset.UTC))
                .update();
        return id;
    }

    private UUID attend(UUID game, String state) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO attendance (id, game_id, player_id, display_name, state, checked_in_at,"
                        + " available_since, matches_played)"
                        + " VALUES (:id, :game, :player, :name, :state, :checkedIn, :available, 0)")
                .param("id", id)
                .param("game", game)
                .param("player", UUID.randomUUID())
                .param("name", "Zorbulon Quimby " + id.toString().substring(0, 4))
                .param("state", state)
                .param("checkedIn", OffsetDateTime.ofInstant(BASE.minusSeconds(60), ZoneOffset.UTC))
                .param("available", OffsetDateTime.ofInstant(BASE.plusSeconds(300), ZoneOffset.UTC))
                .update();
        return id;
    }

    private List<UUID> ready(UUID game, int count) {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ids.add(attend(game, "READY"));
        }
        return ids;
    }

    private static String attendancePath(UUID game, UUID attendance) {
        return "/api/v1/host/games/" + game + "/attendance/" + attendance;
    }

    private static String matchesPath(UUID game) {
        return "/api/v1/host/games/" + game + "/matches";
    }

    private static String confirmBody(int court, List<UUID> four) {
        return "{\"courtNo\":" + court + ",\"teams\":{\"A\":[\"" + four.get(0) + "\",\"" + four.get(1) + "\"],\"B\":[\""
                + four.get(2) + "\",\"" + four.get(3) + "\"]}}";
    }

    private static UUID matchIdOf(HttpResponse<String> confirmed) {
        assertThat(confirmed.statusCode()).as(confirmed.body()).isEqualTo(201);
        return UUID.fromString(JSON.readTree(confirmed.body()).get("matchId").asString());
    }

    private int count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }

    private static String actionOf(String line) {
        return line.substring("action=".length(), line.indexOf(' '));
    }

    private static String outcomeOf(String line) {
        return line.substring(line.indexOf("outcome=") + "outcome=".length(), line.indexOf(" requestId"));
    }

    // ---- TC-12 -----------------------------------------------------------------------------------------------

    @Test
    void approvingAPlayerWritesExactlyOneOkLineWithTheRequestIdOfThatCall() throws Exception {
        UUID game = insertGame();
        UUID guest = attend(game, "PENDING");

        HttpResponse<String> response =
                call(host, "PATCH", attendancePath(game, guest), "{\"state\":\"READY\"}", "audit-req-12");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(capture.lines())
                .containsExactly("action=ATTENDANCE_APPROVE actor=" + host + " game=" + game + " target=" + guest
                        + " outcome=OK requestId=audit-req-12");
    }

    // ---- TC-13 -----------------------------------------------------------------------------------------------

    @Test
    void anotherAccountThatGets403IsAuditedAsDeniedOnEveryHostRouteAndNothingChanges() throws Exception {
        UUID game = insertGame();
        UUID guest = attend(game, "PENDING");
        List<UUID> four = ready(game, 4);
        UUID match = matchIdOf(call(host, "POST", matchesPath(game), confirmBody(1, four)));
        capture.clear();
        int matches = count("play_match");

        List<HttpResponse<String>> refused = List.of(
                call(intruder, "PATCH", attendancePath(game, guest), "{\"state\":\"READY\"}"),
                call(intruder, "PATCH", "/api/v1/host/games/" + game + "/listing", "{\"visibility\":\"LINK_ONLY\"}"),
                call(intruder, "POST", matchesPath(game), confirmBody(2, four)),
                call(intruder, "PATCH", "/api/v1/host/matches/" + match + "/start", ""),
                call(intruder, "PATCH", "/api/v1/host/matches/" + match + "/finish", ""),
                call(intruder, "PATCH", "/api/v1/host/matches/" + match + "/cancel", ""),
                call(
                        intruder,
                        "POST",
                        "/api/v1/host/games/" + game + "/assessments",
                        "{\"attendanceId\":\"" + guest + "\",\"band\":3,\"bandStatus\":\"OBSERVED\"}"));

        assertThat(refused)
                .allSatisfy(r -> assertThat(r.statusCode()).as(r.body()).isEqualTo(403));
        assertThat(capture.lines())
                .hasSize(7)
                .allSatisfy(line -> assertThat(line)
                        .contains("actor=" + intruder)
                        .contains("game=" + game)
                        .contains("outcome=DENIED"));
        assertThat(capture.lines())
                .extracting(AuditLogIT::actionOf)
                .containsExactly(
                        "ATTENDANCE_APPROVE",
                        "GAME_LISTING_SET",
                        "MATCH_CONFIRM",
                        "MATCH_START",
                        "MATCH_FINISH",
                        "MATCH_CANCEL",
                        "SKILL_ASSESS");
        assertThat(count("play_match")).isEqualTo(matches);
        assertThat(jdbc.sql("SELECT state FROM play_match WHERE id = :id")
                        .param("id", match)
                        .query(String.class)
                        .single())
                .isEqualTo("PLANNED");
        assertThat(jdbc.sql("SELECT state FROM attendance WHERE id = :id")
                        .param("id", guest)
                        .query(String.class)
                        .single())
                .isEqualTo("PENDING");
        assertThat(jdbc.sql("SELECT visibility FROM game WHERE id = :id")
                        .param("id", game)
                        .query(String.class)
                        .single())
                .isEqualTo("LINK_ONLY");
    }

    // ---- TC-14 (and the OK / CONFLICT outcomes of every call site) ---------------------------------------------

    @Test
    void everyHostMutationWritesOneLineOfIdsOnlyAndNothingPersonalOrSecretAppears() throws Exception {
        Instant start = Instant.now().plus(Duration.ofHours(1));
        String createBody = "{\"title\":\"Quimby secret title\",\"venue\":\"Hidden Venue Hall\",\"startsAt\":\""
                + OffsetDateTime.ofInstant(start, ZoneOffset.UTC) + "\",\"endsAt\":\""
                + OffsetDateTime.ofInstant(start.plus(Duration.ofHours(3)), ZoneOffset.UTC)
                + "\",\"courtCount\":2,\"matchFormat\":\"DOUBLES\",\"minSets\":6}";
        HttpResponse<String> created = call(host, "POST", "/api/v1/games", createBody);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        UUID game = UUID.fromString(JSON.readTree(created.body()).get("gameId").asString());
        UUID pending = attend(game, "PENDING");
        UUID leaver = attend(game, "READY");
        List<UUID> first = ready(game, 4);
        List<UUID> second = ready(game, 4);

        List<HttpResponse<String>> answers = new ArrayList<>();
        answers.add(call(host, "PATCH", "/api/v1/host/games/" + game + "/listing", "{\"visibility\":\"LINK_ONLY\"}"));
        answers.add(call(host, "PATCH", attendancePath(game, pending), "{\"state\":\"READY\"}"));
        answers.add(call(host, "PATCH", attendancePath(game, leaver), "{\"state\":\"LEFT\"}"));
        UUID matchA = matchIdOf(call(host, "POST", matchesPath(game), confirmBody(1, first)));
        answers.add(call(host, "PATCH", "/api/v1/host/matches/" + matchA + "/start", ""));
        answers.add(call(host, "PATCH", "/api/v1/host/matches/" + matchA + "/finish", ""));
        UUID matchB = matchIdOf(call(host, "POST", matchesPath(game), confirmBody(2, second)));
        answers.add(call(host, "PATCH", "/api/v1/host/matches/" + matchB + "/cancel", ""));
        HttpResponse<String> assessed = call(
                host,
                "POST",
                "/api/v1/host/games/" + game + "/assessments",
                "{\"attendanceId\":\"" + first.get(0) + "\",\"band\":3,\"bandStatus\":\"OBSERVED\",\"note\":\""
                        + SECRET_NOTE + "\"}");
        HttpResponse<String> conflict = call(host, "PATCH", "/api/v1/host/matches/" + matchA + "/finish", "");
        HttpResponse<String> denied =
                call(intruder, "PATCH", attendancePath(game, first.get(1)), "{\"state\":\"LEFT\"}");

        assertThat(answers)
                .allSatisfy(r -> assertThat(r.statusCode()).as(r.body()).isEqualTo(200));
        assertThat(assessed.statusCode()).as(assessed.body()).isEqualTo(201);
        assertThat(conflict.statusCode()).isEqualTo(409);
        assertThat(denied.statusCode()).isEqualTo(403);
        List<String> lines = capture.lines();
        // Create, listing, approve, leave, confirm A, start A, finish A, confirm B, cancel B, conflict, denied. The
        // assessment write is audited by player-service (a stub here), so playmatch writes no OK line for it.
        assertThat(lines)
                .extracting(AuditLogIT::actionOf)
                .containsExactly(
                        "GAME_CREATE",
                        "GAME_LISTING_SET",
                        "ATTENDANCE_APPROVE",
                        "ATTENDANCE_LEAVE",
                        "MATCH_CONFIRM",
                        "MATCH_START",
                        "MATCH_FINISH",
                        "MATCH_CONFIRM",
                        "MATCH_CANCEL",
                        "MATCH_FINISH",
                        "ATTENDANCE_LEAVE");
        assertThat(lines)
                .extracting(AuditLogIT::outcomeOf)
                .containsExactly("OK", "OK", "OK", "OK", "OK", "OK", "OK", "OK", "OK", "CONFLICT", "DENIED");
        assertThat(lines).allSatisfy(line -> assertThat(line).matches(LINE_PATTERN));
        String everything = String.join("\n", lines);
        List<String> forbidden = new ArrayList<>(List.of(
                "Zorbulon",
                "Quimby",
                "Hidden Venue",
                "Friday Badminton",
                "LINK_ONLY",
                "SIGNED_IN",
                "EVERYONE",
                SECRET_NOTE,
                "@",
                "fc_sid",
                "Cookie",
                "127.0.0.1",
                "localhost"));
        forbidden.addAll(issuedTokens);
        assertThat(everything).doesNotContain(forbidden);
    }
}
