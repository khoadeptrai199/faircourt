package com.faircourt.rating;

import static org.assertj.core.api.Assertions.assertThat;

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
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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

/**
 * Match-fit feedback in rating-service (design sections 3, 4, 5; plan TC-01 to TC-10). playmatch-service is a JDK
 * {@link HttpServer} stub that answers the participant route as configured and records every call.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.clean-disabled=false")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class FeedbackIT {

    private static final Instant T = Instant.parse("2026-11-30T12:30:00Z");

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

    @TestConfiguration
    static class ClockOverride {
        @Bean
        @Primary
        Clock testClock() {
            return new TestClock();
        }
    }

    // ---- playmatch stub --------------------------------------------------------------------------------------

    /** What the stub answers next; reset before each test. */
    private static volatile int stubStatus;

    private static volatile String stubBody;
    private static final List<String> STUB_CALLS = new CopyOnWriteArrayList<>();

    private static final HttpServer PLAYMATCH = startStub();

    private static HttpServer startStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", FeedbackIT::answer);
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void answer(HttpExchange exchange) throws IOException {
        STUB_CALLS.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
        byte[] bytes = stubBody.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(stubStatus, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @DynamicPropertySource
    static void playmatchIsTheStub(DynamicPropertyRegistry registry) {
        registry.add(
                "faircourt.services.playmatch-url",
                () -> "http://127.0.0.1:" + PLAYMATCH.getAddress().getPort());
    }

    private static void stubParticipant(UUID attendance, String matchState) {
        stubStatus = 200;
        stubBody = "{\"attendanceId\":\"" + attendance + "\",\"matchState\":\"" + matchState + "\"}";
    }

    // ---- setup and helpers -----------------------------------------------------------------------------------

    @Autowired
    Flyway flyway;

    @Autowired
    JdbcClient jdbc;

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private final UUID game = UUID.randomUUID();
    private final UUID match = UUID.randomUUID();
    private final UUID attendance = UUID.randomUUID();

    @BeforeEach
    void reset() {
        TestDatabase.reset(jdbc, flyway);
        STUB_CALLS.clear();
        stubParticipant(attendance, "FINISHED");
    }

    private HttpResponse<String> post(String body) throws Exception {
        return http.send(
                HttpRequest.newBuilder(
                                URI.create("http://localhost:" + port + "/internal/v1/games/" + game + "/feedback"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String byAttendance(UUID attendanceId, UUID matchId, String fit) {
        return "{\"attendanceId\":\"" + attendanceId + "\",\"matchId\":\"" + matchId + "\",\"fit\":\"" + fit + "\"}";
    }

    private long rows() {
        return jdbc.sql("SELECT count(*) FROM match_feedback").query(Long.class).single();
    }

    private HttpResponse<String> answered(String query) throws Exception {
        return http.send(
                HttpRequest.newBuilder(
                                URI.create("http://localhost:" + port + "/internal/v1/feedback/answered" + query))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    // ---- tests -----------------------------------------------------------------------------------------------

    @Test
    void aParticipantOfAFinishedMatchStoresOneAnswerAndGetsOnlyTheFit() throws Exception {
        HttpResponse<String> response = post(byAttendance(attendance, match, "ABOUT_RIGHT"));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(response.body()).isEqualTo("{\"fit\":\"ABOUT_RIGHT\"}");
        JsonAllowlist.assertOnlyFields(response.body(), "fit");
        assertThat(response.headers().firstValue("Cache-Control"))
                .hasValueSatisfying(v -> assertThat(v).contains("no-store"));
        assertThat(rows()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT match_id, attendance_id, fit, created_at FROM match_feedback")
                        .query((rs, i) -> List.of(
                                rs.getObject("match_id", UUID.class),
                                rs.getObject("attendance_id", UUID.class),
                                rs.getString("fit"),
                                rs.getObject("created_at", java.time.OffsetDateTime.class)
                                        .toInstant()))
                        .single())
                .containsExactly(match, attendance, "ABOUT_RIGHT", T);
        assertThat(STUB_CALLS).hasSize(1);
        assertThat(STUB_CALLS.get(0))
                .isEqualTo("GET /internal/v1/games/" + game + "/matches/" + match + "/participant?attendanceId="
                        + attendance);
    }

    @Test
    void aMemberIsAskedByUserIdAndTheStoredRowUsesTheAttendanceIdPlaymatchAnswered() throws Exception {
        UUID user = UUID.randomUUID();

        HttpResponse<String> response =
                post("{\"userId\":\"" + user + "\",\"matchId\":\"" + match + "\",\"fit\":\"TOO_HARD\"}");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(STUB_CALLS).hasSize(1);
        assertThat(STUB_CALLS.get(0)).endsWith("/participant?userId=" + user).doesNotContain("attendanceId");
        assertThat(jdbc.sql("SELECT attendance_id FROM match_feedback")
                        .query(UUID.class)
                        .single())
                .isEqualTo(attendance);
    }

    @Test
    void eachOfTheThreeFitsIsStoredAsSent() throws Exception {
        for (String fit : List.of("TOO_EASY", "ABOUT_RIGHT", "TOO_HARD")) {
            UUID otherMatch = UUID.randomUUID();

            HttpResponse<String> response = post(byAttendance(attendance, otherMatch, fit));

            assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
            assertThat(jdbc.sql("SELECT fit FROM match_feedback WHERE match_id = :m")
                            .param("m", otherMatch)
                            .query(String.class)
                            .single())
                    .isEqualTo(fit);
        }
        assertThat(rows()).isEqualTo(3);
    }

    @Test
    void aCallerThatPlaymatchDoesNotKnowInThatMatchGets404AndNoRow() throws Exception {
        stubStatus = 404;
        stubBody = "{\"code\":\"NOT_FOUND\",\"message\":\"Not found.\",\"requestId\":\"x\"}";

        HttpResponse<String> response = post(byAttendance(attendance, match, "TOO_EASY"));

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("\"code\":\"NOT_FOUND\"");
        assertThat(rows()).isZero();
    }

    @Test
    void aMatchThatIsNotFinishedGets409AndNoRow() throws Exception {
        for (String state : List.of("PLANNED", "ACTIVE", "CANCELLED")) {
            stubParticipant(attendance, state);

            HttpResponse<String> response = post(byAttendance(attendance, match, "TOO_EASY"));

            assertThat(response.statusCode()).as(state + " " + response.body()).isEqualTo(409);
            assertThat(response.body()).contains("\"code\":\"STATE_CONFLICT\"");
            assertThat(rows()).as(state).isZero();
        }
    }

    @Test
    void aSecondAnswerGets409AndKeepsTheFirstFit() throws Exception {
        assertThat(post(byAttendance(attendance, match, "TOO_EASY")).statusCode())
                .isEqualTo(201);

        HttpResponse<String> second = post(byAttendance(attendance, match, "TOO_HARD"));

        assertThat(second.statusCode()).as(second.body()).isEqualTo(409);
        assertThat(second.body()).contains("\"code\":\"STATE_CONFLICT\"");
        assertThat(rows()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT fit FROM match_feedback")
                        .query(String.class)
                        .single())
                .isEqualTo("TOO_EASY");
    }

    @Test
    void twoParallelAnswersForTheSameMatchAndPlayerStoreExactlyOne() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Integer>> calls = new ArrayList<>();
        for (String fit : List.of("TOO_EASY", "TOO_HARD")) {
            calls.add(() -> {
                start.await();
                return post(byAttendance(attendance, match, fit)).statusCode();
            });
        }
        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> call : calls) {
            futures.add(pool.submit(call));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get());
        }
        pool.shutdown();

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(rows()).isEqualTo(1);
    }

    @Test
    void invalidRequestsGet400ThePlaymatchStubIsNotCalledAndNothingIsStored() throws Exception {
        String a = attendance.toString();
        String m = match.toString();
        List<String> bodies = List.of(
                "{\"attendanceId\":\"" + a + "\",\"matchId\":\"" + m + "\",\"fit\":\"GOOD\"}",
                "{\"attendanceId\":\"" + a + "\",\"matchId\":\"" + m + "\"}",
                "{\"attendanceId\":\"" + a + "\",\"fit\":\"TOO_EASY\"}",
                "{\"attendanceId\":\"" + a + "\",\"matchId\":\"x\",\"fit\":\"TOO_EASY\"}",
                "{\"userId\":\"" + a + "\",\"attendanceId\":\"" + a + "\",\"matchId\":\"" + m
                        + "\",\"fit\":\"TOO_EASY\"}",
                "{\"matchId\":\"" + m + "\",\"fit\":\"TOO_EASY\"}",
                "not json");

        for (String body : bodies) {
            HttpResponse<String> response = post(body);

            assertThat(response.statusCode())
                    .as(body + " -> " + response.body())
                    .isEqualTo(400);
            assertThat(response.body()).contains("\"code\":\"VALIDATION_FAILED\"");
        }
        assertThat(STUB_CALLS).isEmpty();
        assertThat(rows()).isZero();
    }

    @Test
    void playmatchDownOrFailingGives503WithOneCallAndNoRow() throws Exception {
        stubStatus = 500;
        stubBody = "{}";

        HttpResponse<String> failing = post(byAttendance(attendance, match, "TOO_EASY"));

        assertThat(failing.statusCode()).isEqualTo(503);
        assertThat(failing.body()).contains("\"code\":\"SERVICE_UNAVAILABLE\"");
        assertThat(STUB_CALLS).hasSize(1);
        assertThat(rows()).isZero();
    }

    @Test
    void anUnreadablePlaymatchAnswerOrAnUnknownMatchStateGives503AndNoRow() throws Exception {
        stubStatus = 200;
        stubBody = "not json at all";
        HttpResponse<String> unreadable = post(byAttendance(attendance, match, "TOO_EASY"));
        stubParticipant(attendance, "WEIRD");
        HttpResponse<String> unknownState = post(byAttendance(attendance, match, "TOO_EASY"));

        for (HttpResponse<String> response : List.of(unreadable, unknownState)) {
            assertThat(response.statusCode()).as(response.body()).isEqualTo(503);
            assertThat(response.body()).contains("\"code\":\"SERVICE_UNAVAILABLE\"");
        }
        assertThat(rows()).isZero();
    }

    @Test
    void answeredRouteSaysTrueForAStoredAnswerFalseForAnotherAttendanceAnd400ForABadId() throws Exception {
        assertThat(post(byAttendance(attendance, match, "TOO_EASY")).statusCode())
                .isEqualTo(201);

        HttpResponse<String> yes = answered("?matchId=" + match + "&attendanceId=" + attendance);
        HttpResponse<String> other = answered("?matchId=" + match + "&attendanceId=" + UUID.randomUUID());
        HttpResponse<String> bad = answered("?matchId=" + match + "&attendanceId=x");

        assertThat(yes.statusCode()).isEqualTo(200);
        assertThat(yes.body()).isEqualTo("{\"answered\":true}");
        JsonAllowlist.assertOnlyFields(yes.body(), "answered");
        assertThat(other.body()).isEqualTo("{\"answered\":false}");
        assertThat(bad.statusCode()).isEqualTo(400);
    }
}
