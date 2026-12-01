package com.faircourt.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Match-fit feedback when rating-service does not listen at all (AD-15, design D-3): the answer is a 503 and nothing is
 * retried, while {@code /me} still answers with {@code feedbackDue} null and the rest intact.
 */
class FeedbackRatingDownIT extends LoginTestBase {

    private static final String GAME = StubService.OPEN_GAME_ID;
    private static final String MATCH = "77777777-7777-7777-7777-777777777777";
    private static final String OWN_ATTENDANCE = "88888888-8888-8888-8888-888888888888";

    @DynamicPropertySource
    static void playmatchIsTheStubAndRatingIsDown(DynamicPropertyRegistry registry) {
        registry.add("faircourt.services.playmatch-url", STUB::url);
        registry.add("faircourt.services.rating-url", StubService::closedPortUrl);
    }

    private void signIn() throws Exception {
        HttpResponse<String> login = postJson(
                "/api/v1/auth/login", loginJson("host@faircourt.local", StubService.ACCOUNT_PASSWORD), bootstrap());
        assertThat(login.statusCode()).as(login.body()).isEqualTo(200);
    }

    @Test
    void postIs503AndMeHasFeedbackDueNullWhileRatingIsDown() throws Exception {
        signIn();
        assertThat(send("POST", "/api/v1/games/" + GAME + "/join", bootstrap()).statusCode())
                .isIn(200, 201);
        STUB.myAttendanceExtra("\"attendanceId\":\"" + OWN_ATTENDANCE + "\",\"lastFinishedMatch\":{\"matchId\":\""
                + MATCH + "\",\"matchNo\":4,\"courtNo\":2}");

        HttpResponse<String> post = postJson(
                "/api/v1/games/" + GAME + "/me/feedback",
                "{\"matchId\":\"" + MATCH + "\",\"fit\":\"TOO_EASY\"}",
                bootstrap());
        HttpResponse<String> me = get("/api/v1/games/" + GAME + "/me");

        assertThat(post.statusCode()).as(post.body()).isEqualTo(503);
        assertThat(post.body()).contains("\"code\":\"SERVICE_UNAVAILABLE\"");
        assertThat(me.statusCode()).as(me.body()).isEqualTo(200);
        assertThat(me.body()).isEqualTo("{\"attendanceState\":\"READY\",\"assignment\":null,\"feedbackDue\":null}");
    }

    private HttpResponse<String> postJson(String path, String json, Map<String, String> headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        headers.forEach(request::header);
        return browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
