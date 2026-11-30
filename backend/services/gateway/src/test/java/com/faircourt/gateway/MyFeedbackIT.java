package com.faircourt.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.testsupport.JsonAllowlist;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * Match-fit feedback, gateway side (blueprint section 13; Match-fit feedback design 3.1, 3.2, D-3). playmatch-service,
 * rating-service and auth-service are stubs. Covers TC-17 to TC-20: the answer and what rating-service is sent, the 401
 * and CSRF refusals, the errors passed through, and {@code feedbackDue} in {@code /me} with its degrade rule.
 */
@ExtendWith(OutputCaptureExtension.class)
class MyFeedbackIT extends GuestTestBase {

    private static final String GAME = StubService.OPEN_GAME_ID;
    private static final String MATCH = "77777777-7777-7777-7777-777777777777";
    private static final String OWN_ATTENDANCE = "88888888-8888-8888-8888-888888888888";

    private void signIn() throws Exception {
        HttpResponse<String> login = postJson(
                "/api/v1/auth/login", loginJson("host@faircourt.local", StubService.ACCOUNT_PASSWORD), bootstrap());
        assertThat(login.statusCode()).as(login.body()).isEqualTo(200);
    }

    private static String feedbackBody(String matchId, String fit) {
        return "{\"matchId\":\"" + matchId + "\",\"fit\":\"" + fit + "\"}";
    }

    private HttpResponse<String> giveFeedback(String gameId, String json) throws Exception {
        return postJson("/api/v1/games/" + gameId + "/me/feedback", json, bootstrap());
    }

    private HttpResponse<String> me(String gameId) throws Exception {
        return get("/api/v1/games/" + gameId + "/me");
    }

    private List<StubService.Received> callsTo(String suffix) {
        return STUB.received().stream().filter(r -> r.path().endsWith(suffix)).toList();
    }

    /** Checks in a guest and registers its token with the auth stub; returns the attendance id. */
    private UUID guestCheckedIn() throws Exception {
        UUID attendanceId = UUID.randomUUID();
        HttpResponse<String> response = checkIn(OPEN_CODE, guestJson("Mai"));
        STUB.knownGuestToken(tokenOf(guestCookieOf(response)), attendanceId.toString());
        return attendanceId;
    }

    private void playmatchKnowsAMemberWithAFinishedMatch(boolean inMatch) throws Exception {
        signIn();
        assertThat(send("POST", "/api/v1/games/" + GAME + "/join", bootstrap()).statusCode())
                .isIn(200, 201);
        String lastFinished = "\"attendanceId\":\"" + OWN_ATTENDANCE + "\",\"lastFinishedMatch\":" + "{\"matchId\":\""
                + MATCH + "\",\"matchNo\":4,\"courtNo\":2}";
        STUB.myAttendanceExtra(lastFinished);
        if (inMatch) {
            STUB.myAttendanceAssignment("{\"matchNo\":5,\"courtNo\":1,\"matchState\":\"PLANNED\"}");
        }
    }

    @Test
    void aMemberAnswersAndRatingGetsTheSessionUserIdTheMatchAndTheFitAndNoCookie() throws Exception {
        signIn();
        String spoof = "{\"matchId\":\"" + MATCH + "\",\"fit\":\"TOO_HARD\",\"userId\":\"" + UUID.randomUUID()
                + "\",\"attendanceId\":\"" + UUID.randomUUID() + "\"}";

        HttpResponse<String> response = giveFeedback(GAME, spoof);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(response.body()).isEqualTo("{\"fit\":\"TOO_HARD\"}");
        JsonAllowlist.assertOnlyFields(response.body(), "fit");
        assertThat(response.headers().firstValue("Cache-Control"))
                .hasValueSatisfying(v -> assertThat(v).contains("no-store"));
        List<StubService.Received> calls = callsTo("/feedback");
        assertThat(calls).hasSize(1);
        StubService.Received call = calls.getFirst();
        assertThat(call.method()).isEqualTo("POST");
        assertThat(call.path()).isEqualTo("/internal/v1/games/" + GAME + "/feedback");
        assertThat(call.body())
                .contains("\"userId\":\"" + StubService.ACCOUNT_USER_ID + "\"")
                .contains("\"matchId\":\"" + MATCH + "\"")
                .contains("\"fit\":\"TOO_HARD\"")
                .doesNotContain("attendanceId");
        assertThat(call.headers().getFirst("Cookie")).isNull();
        assertThat(call.headers().getFirst("X-Request-Id")).isNotBlank();
    }

    @Test
    void aGuestAnswersAndRatingGetsTheResolvedAttendanceIdNotAUserId() throws Exception {
        UUID attendanceId = guestCheckedIn();

        HttpResponse<String> response = giveFeedback(StubService.GUEST_GAME_ID, feedbackBody(MATCH, "ABOUT_RIGHT"));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(response.body()).isEqualTo("{\"fit\":\"ABOUT_RIGHT\"}");
        StubService.Received call = callsTo("/feedback").getFirst();
        assertThat(call.body())
                .contains("\"attendanceId\":\"" + attendanceId + "\"")
                .doesNotContain("userId");
        assertThat(call.headers().getFirst("Cookie")).isNull();
    }

    @Test
    void withoutACredentialAStaleGuestCookieOrACsrfTokenNothingIsForwardedToRating() throws Exception {
        String path = "/api/v1/games/" + GAME + "/me/feedback";

        HttpResponse<String> anonymous = giveFeedback(GAME, feedbackBody(MATCH, "TOO_EASY"));
        HttpResponse<String> noCsrf = postJson(path, feedbackBody(MATCH, "TOO_EASY"), Map.of());
        // A guest cookie the auth stub does not know: expired, revoked or unknown.
        checkIn(OPEN_CODE, guestJson("Mai"));
        HttpResponse<String> stale = giveFeedback(GAME, feedbackBody(MATCH, "TOO_EASY"));

        assertThat(anonymous.statusCode()).isEqualTo(401);
        assertThat(anonymous.body()).contains("\"code\":\"UNAUTHENTICATED\"");
        assertThat(noCsrf.statusCode()).isEqualTo(403);
        assertThat(noCsrf.body()).contains("\"code\":\"CSRF_TOKEN_INVALID\"");
        assertThat(stale.statusCode()).isEqualTo(401);
        assertThat(stale.body()).contains("\"code\":\"GUEST_ACCESS_EXPIRED\"");
        assertThat(callsTo("/feedback")).isEmpty();
    }

    @Test
    void theIdentityIsCheckedBeforeTheBodyIsReadSoABadBodyWithoutACredentialIs401() throws Exception {
        HttpResponse<String> anonymous = giveFeedback(GAME, "{not json");
        // A guest cookie the auth stub does not know: expired, revoked or unknown.
        checkIn(OPEN_CODE, guestJson("Mai"));
        HttpResponse<String> stale = giveFeedback(GAME, "{not json");

        assertThat(anonymous.statusCode()).isEqualTo(401);
        assertThat(anonymous.body()).contains("\"code\":\"UNAUTHENTICATED\"");
        assertThat(stale.statusCode()).isEqualTo(401);
        assertThat(stale.body()).contains("\"code\":\"GUEST_ACCESS_EXPIRED\"");
        assertThat(callsTo("/feedback")).isEmpty();
    }

    @Test
    void aGuestMeAnswerHasOnlyTheAllowedFieldsAndNeverTheAttendanceId() throws Exception {
        UUID attendanceId = guestCheckedIn();
        STUB.myAttendanceExtra("\"attendanceId\":\"" + attendanceId + "\",\"lastFinishedMatch\":" + "{\"matchId\":\""
                + MATCH + "\",\"matchNo\":1,\"courtNo\":1}");

        HttpResponse<String> response = me(StubService.GUEST_GAME_ID);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.body()).contains("\"feedbackDue\":{").doesNotContain("attendanceId");
        JsonAllowlist.assertOnlyFields(
                response.body(),
                "attendanceState",
                "assignment",
                "feedbackDue",
                "feedbackDue.matchId",
                "feedbackDue.matchNo",
                "feedbackDue.courtNo");
    }

    @Test
    void aMalformedGameIdIs404AndOtherMethodsAreRefusedAndNothingIsForwarded() throws Exception {
        signIn();

        HttpResponse<String> malformed = giveFeedback("not-a-uuid", feedbackBody(MATCH, "TOO_EASY"));

        assertThat(malformed.statusCode()).isEqualTo(404);
        for (String method : new String[] {"GET", "PUT", "PATCH", "DELETE"}) {
            assertThat(send(method, "/api/v1/games/" + GAME + "/me/feedback", bootstrap())
                            .statusCode())
                    .as(method)
                    .isEqualTo(403);
        }
        assertThat(callsTo("/feedback")).isEmpty();
    }

    @Test
    void aBadFitAMissingOrMalformedMatchIdOrABodyThatIsNotJsonIs400AndNothingIsForwarded() throws Exception {
        signIn();

        List<String> bodies = List.of(
                feedbackBody(MATCH, "GOOD"),
                "{\"matchId\":\"" + MATCH + "\"}",
                "{\"fit\":\"TOO_EASY\"}",
                feedbackBody("x", "TOO_EASY"),
                "{\"matchId\":null,\"fit\":null}",
                "{not json");
        for (String json : bodies) {
            HttpResponse<String> response = giveFeedback(GAME, json);
            assertThat(response.statusCode()).as(json).isEqualTo(400);
            assertThat(response.body()).as(json).contains("\"code\":\"VALIDATION_FAILED\"");
        }
        HttpResponse<String> notJson = send(
                "POST",
                "/api/v1/games/" + GAME + "/me/feedback",
                Map.of(
                        "Content-Type",
                        "text/plain",
                        bootstrap().keySet().iterator().next(),
                        bootstrapToken()));
        assertThat(notJson.statusCode()).isEqualTo(400);
        assertThat(callsTo("/feedback")).isEmpty();
    }

    private String bootstrapToken() throws Exception {
        return bootstrap().values().iterator().next();
    }

    @Test
    void errorsOfRatingPassThroughAndAFailingOrUnknownAnswerOfRatingIs503() throws Exception {
        signIn();
        String error = "{\"code\":\"X\",\"message\":\"m\",\"requestId\":\"from-service\"}";

        STUB.feedbackAnswer(404, error);
        HttpResponse<String> notFound = giveFeedback(GAME, feedbackBody(MATCH, "TOO_EASY"));
        STUB.feedbackAnswer(409, error);
        HttpResponse<String> conflict = giveFeedback(GAME, feedbackBody(MATCH, "TOO_EASY"));
        STUB.feedbackAnswer(400, error);
        HttpResponse<String> invalid = giveFeedback(GAME, feedbackBody(MATCH, "TOO_EASY"));
        STUB.feedbackAnswer(500, error);
        HttpResponse<String> failing = giveFeedback(GAME, feedbackBody(MATCH, "TOO_EASY"));
        STUB.feedbackAnswer(201, "not json at all");
        HttpResponse<String> unreadable = giveFeedback(GAME, feedbackBody(MATCH, "TOO_EASY"));
        STUB.feedbackAnswer(201, "{\"fit\":\"X\"}");
        HttpResponse<String> unknownFit = giveFeedback(GAME, feedbackBody(MATCH, "TOO_EASY"));

        assertThat(notFound.statusCode()).isEqualTo(404);
        assertThat(notFound.body()).contains("\"code\":\"NOT_FOUND\"");
        assertThat(conflict.statusCode()).isEqualTo(409);
        assertThat(conflict.body()).contains("\"code\":\"STATE_CONFLICT\"");
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(invalid.body()).contains("\"code\":\"VALIDATION_FAILED\"");
        for (HttpResponse<String> response : List.of(failing, unreadable, unknownFit)) {
            assertThat(response.statusCode()).as(response.body()).isEqualTo(503);
            assertThat(response.body()).contains("\"code\":\"SERVICE_UNAVAILABLE\"");
        }
        // One call per request: a write is never retried.
        assertThat(callsTo("/feedback")).hasSize(6);
    }

    @Test
    void meOffersTheFinishedMatchUntilItIsAnsweredAndNeverShowsTheAttendanceId() throws Exception {
        playmatchKnowsAMemberWithAFinishedMatch(false);
        STUB.answeredAnswer(200, false);

        HttpResponse<String> due = me(GAME);
        STUB.answeredAnswer(200, true);
        HttpResponse<String> answered = me(GAME);

        assertThat(due.statusCode()).as(due.body()).isEqualTo(200);
        assertThat(due.body())
                .isEqualTo("{\"attendanceState\":\"READY\",\"assignment\":null,\"feedbackDue\":{\"matchId\":\"" + MATCH
                        + "\",\"matchNo\":4,\"courtNo\":2}}")
                .doesNotContain(OWN_ATTENDANCE, "attendanceId", "lastFinishedMatch");
        JsonAllowlist.assertOnlyFields(
                due.body(),
                "attendanceState",
                "assignment",
                "feedbackDue",
                "feedbackDue.matchId",
                "feedbackDue.matchNo",
                "feedbackDue.courtNo");
        assertThat(answered.body())
                .isEqualTo("{\"attendanceState\":\"READY\",\"assignment\":null,\"feedbackDue\":null}");
        StubService.Received ask = callsTo("/answered").getFirst();
        assertThat(ask.query()).isEqualTo("matchId=" + MATCH + "&attendanceId=" + OWN_ATTENDANCE);
        assertThat(ask.headers().getFirst("Cookie")).isNull();
    }

    @Test
    void meHasNoFeedbackDueWhileTheCallerIsInAMatchAndRatingIsNotAsked() throws Exception {
        playmatchKnowsAMemberWithAFinishedMatch(true);
        STUB.answeredAnswer(200, false);

        HttpResponse<String> response = me(GAME);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.body())
                .isEqualTo("{\"attendanceState\":\"READY\",\"assignment\":"
                        + "{\"matchNo\":5,\"courtNo\":1,\"matchState\":\"PLANNED\"},\"feedbackDue\":null}");
        assertThat(callsTo("/answered")).isEmpty();
    }

    @Test
    void whenRatingFailsOrAnswersBadlyMeStillAnswersWithFeedbackDueNullAndTheRestIntact() throws Exception {
        playmatchKnowsAMemberWithAFinishedMatch(false);

        STUB.answeredAnswer(500, false);
        HttpResponse<String> failing = me(GAME);
        STUB.answeredAnswer(404, false);
        HttpResponse<String> notFound = me(GAME);

        for (HttpResponse<String> response : List.of(failing, notFound)) {
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            assertThat(response.body())
                    .isEqualTo("{\"attendanceState\":\"READY\",\"assignment\":null,\"feedbackDue\":null}");
        }
    }

    @Test
    void aGuestMeOffersTheFinishedMatchAndAsksRatingWithItsOwnAttendanceId() throws Exception {
        UUID attendanceId = guestCheckedIn();
        STUB.myAttendanceExtra("\"attendanceId\":\"" + attendanceId + "\",\"lastFinishedMatch\":" + "{\"matchId\":\""
                + MATCH + "\",\"matchNo\":1,\"courtNo\":1}");

        HttpResponse<String> response = me(StubService.GUEST_GAME_ID);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.body()).contains("\"feedbackDue\":{\"matchId\":\"" + MATCH + "\"");
        assertThat(callsTo("/answered").getFirst().query()).contains("attendanceId=" + attendanceId);
    }

    @Test
    void theFitTheMatchAndTheIdsNeverAppearInTheLog(CapturedOutput output) throws Exception {
        signIn();

        giveFeedback(GAME, feedbackBody(MATCH, "TOO_HARD"));

        assertThat(output.getAll()).doesNotContain(MATCH, "TOO_HARD", StubService.ACCOUNT_PASSWORD);
    }
}
