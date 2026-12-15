package com.faircourt.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.testsupport.JsonAllowlist;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * End-to-end smoke test of blueprint section 0 steps 1 to 5 against the running Compose stack, through the gateway
 * only (F15). The steps share state and run in order; each simulated browser has its own cookie jar. Steps 2 to 5 use
 * a fresh game the host creates in the test, so repeated runs never touch the seeded demo game.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class HostGuestFlowE2E {

    private static final String SEED_VENUE = "Demo venue (local seed)";
    private static final String GUEST_NAME =
            "E2E Guest " + UUID.randomUUID().toString().substring(0, 8);

    private static final String[] PUBLIC_KEYS = {
        "gameId",
        "title",
        "venue",
        "startsAt",
        "endsAt",
        "courtCount",
        "state",
        "matchFormat",
        "minSets",
        "pricePerPerson",
        "pricePerPerson.male",
        "pricePerPerson.male.minVnd",
        "pricePerPerson.male.maxVnd",
        "pricePerPerson.female",
        "pricePerPerson.female.minVnd",
        "pricePerPerson.female.maxVnd"
    };

    /** Keys of "My game" (own state only): no other player, team, band or id of an attendance. */
    private static final String[] MY_GAME_KEYS = {
        "attendanceState",
        "assignment",
        "assignment.matchNo",
        "assignment.courtNo",
        "assignment.matchState",
        "feedbackDue",
        "feedbackDue.matchId",
        "feedbackDue.matchNo",
        "feedbackDue.courtNo"
    };

    private final Browser host = new Browser();
    private final Browser guest = new Browser();
    private final Browser anonymous = new Browser();
    private final Browser other = new Browser();

    private UUID gameId;
    private String publicCode;
    private UUID guestId;
    private UUID firstMatch;
    private int firstMatchNo;
    private UUID secondMatch;
    private List<UUID> secondLineup;
    /** Attendance of each member that joined at step 2, mapped to the email that member logged in with. */
    private final Map<UUID, String> memberEmails = new HashMap<>();

    @BeforeAll
    void stackIsUpAndHostIsSignedIn() throws Exception {
        Browser.waitForGateway();
        String hostEmail = System.getenv("DEMO_HOST_EMAIL");
        assertThat(hostEmail).as("DEMO_HOST_EMAIL").isNotBlank();
        host.login(hostEmail);
        guest.csrf();
        anonymous.csrf();
    }

    // ---- step 1: public sample page (TC-01) ----

    @Test
    @Order(1)
    void anonymousReadsTheSeededSamplePageWithPublicKeysOnly() throws Exception {
        Browser.Answer games = host.get("/api/v1/host/games");
        assertThat(games.status()).isEqualTo(200);
        String sampleCode = null;
        for (JsonNode game : games.json().get("games")) {
            if (SEED_VENUE.equals(game.get("venue").asString())) {
                sampleCode = game.get("publicCode").asString();
                break;
            }
        }
        assertThat(sampleCode).as("seeded sample game of the host").isNotNull();

        Browser.Answer page = anonymous.get("/api/v1/public/games/" + sampleCode);

        assertThat(page.status()).isEqualTo(200);
        JsonAllowlist.assertOnlyFields(page.body(), PUBLIC_KEYS);
        assertThat(page.json().get("courtCount").asInt()).isEqualTo(2);
        assertThat(page.json().get("title").asString()).isNotBlank();
        assertThat(page.json().get("venue").asString()).isEqualTo(SEED_VENUE);
        assertThat(page.json().get("startsAt").asString()).isNotBlank();
        assertThat(page.json().get("endsAt").asString()).isNotBlank();
    }

    // ---- step 2: host creates the game, 8 members join, guest checks in (TC-02, TC-03) ----

    @Test
    @Order(2)
    void hostCreatesATwoCourtDoublesGameAndEightMembersJoinPendingAndTheHostApprovesThem() throws Exception {
        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).plusHours(1).truncatedTo(ChronoUnit.MINUTES);
        ObjectNode request = Browser.JSON
                .createObjectNode()
                .put("title", "E2E smoke " + UUID.randomUUID().toString().substring(0, 8))
                .put("venue", "E2E venue")
                .put("startsAt", start.toString())
                .put("endsAt", start.plusHours(2).toString())
                .put("courtCount", 2)
                .put("matchFormat", "DOUBLES")
                .put("minSets", 6);
        Browser.Answer created = host.post("/api/v1/games", request);
        assertThat(created.status()).as(Browser.label(created)).isEqualTo(201);
        gameId = UUID.fromString(created.json().get("gameId").asString());
        publicCode = created.json().get("publicCode").asString();

        Set<UUID> known = new HashSet<>();
        for (int n = 1; n <= 8; n++) {
            String email = "player" + n + "@faircourt.local";
            Browser member = new Browser().login(email);
            Browser.Answer joined = member.post("/api/v1/games/" + gameId + "/join", null);
            assertThat(joined.status())
                    .as("join of player" + n + " " + Browser.label(joined))
                    .isIn(200, 201);
            assertThat(joined.json().get("attendanceState").asString())
                    .as("a member join starts PENDING (OD-42): player" + n)
                    .isEqualTo("PENDING");
            for (JsonNode player : board().get("players")) {
                UUID id = UUID.fromString(player.get("attendanceId").asString());
                if (known.add(id)) {
                    memberEmails.put(id, email);
                }
            }
        }
        assertThat(memberEmails).hasSize(8);

        // Every member waits for the host (Public signup OD-42 = b); the host approves each one.
        for (UUID attendanceId : memberEmails.keySet()) {
            Browser.Answer approved = host.patch(
                    attendancePath(attendanceId),
                    Browser.JSON.createObjectNode().put("state", "READY"));
            assertThat(approved.status()).as(Browser.label(approved)).isEqualTo(200);
        }

        List<JsonNode> ready = new ArrayList<>();
        for (JsonNode player : board().get("players")) {
            if ("READY".equals(player.get("state").asString())) {
                ready.add(player);
            }
        }
        assertThat(ready).hasSize(8);
    }

    @Test
    @Order(3)
    void guestChecksInPendingAndSeesOnlyThatOnTheirOwnPage() throws Exception {
        ObjectNode request = Browser.JSON.createObjectNode().put("displayName", GUEST_NAME);
        request.putObject("answers")
                .put("serve", 2)
                .put("rally", 2)
                .put("movement", 2)
                .put("positioning", 2);

        Browser.Answer checkedIn = guest.post("/api/v1/public/games/" + publicCode + "/guests", request);

        assertThat(checkedIn.status()).as(Browser.label(checkedIn)).isEqualTo(201);
        assertThat(checkedIn.json().get("attendanceState").asString()).isEqualTo("PENDING");
        assertThat(checkedIn.json().get("message").asString()).isEqualTo("Waiting for host approval");

        Browser.Answer me = guest.get("/api/v1/games/" + gameId + "/me");
        assertThat(me.status()).isEqualTo(200);
        JsonAllowlist.assertOnlyFields(me.body(), MY_GAME_KEYS);
        assertThat(me.json().get("attendanceState").asString()).isEqualTo("PENDING");
        assertThat(isNullOrMissing(me.json(), "assignment")).isTrue();

        guestId = attendanceIdOf(board(), GUEST_NAME);
    }

    // ---- step 3: approve, suggest, confirm (TC-04) ----

    @Test
    @Order(4)
    void hostApprovesTheGuestAndConfirmsASuggestedMatchOnCourtOne() throws Exception {
        Browser.Answer approved = host.patch(
                attendancePath(guestId), Browser.JSON.createObjectNode().put("state", "READY"));
        assertThat(approved.status()).as(Browser.label(approved)).isEqualTo(200);

        Browser.Answer suggestions = host.post(suggestionsPath(), Browser.JSON.createObjectNode());
        assertThat(suggestions.status()).isEqualTo(200);
        JsonNode list = suggestions.json().get("suggestions");
        assertThat(list.size()).as("suggestions with nine READY players").isGreaterThanOrEqualTo(1);

        List<UUID> a = ids(list.get(0).get("teams").get("A"));
        List<UUID> b = ids(list.get(0).get("teams").get("B"));
        if (!a.contains(guestId) && !b.contains(guestId)) {
            b.set(1, guestId); // swap the guest in, replacing one player of the proposal
        }
        Browser.Answer confirmed = host.post(matchesPath(), confirmBody(1, a, b));

        assertThat(confirmed.status()).as(Browser.label(confirmed)).isEqualTo(201);
        assertThat(confirmed.json().get("state").asString()).isEqualTo("PLANNED");
        assertThat(confirmed.json().get("courtNo").asInt()).isEqualTo(1);
        firstMatch = UUID.fromString(confirmed.json().get("matchId").asString());
        firstMatchNo = confirmed.json().get("matchNo").asInt();

        JsonNode court1 = courtOf(board(), 1);
        assertThat(court1.get("match").get("matchId").asString()).isEqualTo(firstMatch.toString());
        List<UUID> onBoard = union(
                ids(court1.get("match").get("teams").get("A")),
                ids(court1.get("match").get("teams").get("B")));
        assertThat(onBoard).containsExactlyInAnyOrderElementsOf(union(a, b));

        Browser.Answer me = guest.get("/api/v1/games/" + gameId + "/me");
        assertThat(me.status()).isEqualTo(200);
        JsonAllowlist.assertOnlyFields(me.body(), MY_GAME_KEYS);
        assertThat(me.json().get("assignment").get("matchNo").asInt()).isEqualTo(firstMatchNo);
        assertThat(me.json().get("assignment").get("courtNo").asInt()).isEqualTo(1);
        assertThat(me.json().get("assignment").get("matchState").asString()).isEqualTo("PLANNED");
    }

    // ---- step 4: start, finish, feedback, suggestions again (TC-05, TC-06, TC-07) ----

    @Test
    @Order(5)
    void startAndFinishShowTheGuestPlayingThenReadyWithFeedbackDue() throws Exception {
        Browser.Answer started = host.patch("/api/v1/host/matches/" + firstMatch + "/start", null);
        assertThat(started.status()).as(Browser.label(started)).isEqualTo(200);

        Browser.Answer playing = guest.get("/api/v1/games/" + gameId + "/me");
        JsonAllowlist.assertOnlyFields(playing.body(), MY_GAME_KEYS);
        assertThat(playing.json().get("attendanceState").asString()).isEqualTo("PLAYING");
        assertThat(playing.json().get("assignment").get("matchState").asString())
                .isEqualTo("ACTIVE");

        Browser.Answer finished = host.patch("/api/v1/host/matches/" + firstMatch + "/finish", null);
        assertThat(finished.status()).as(Browser.label(finished)).isEqualTo(200);

        Browser.Answer after = guest.get("/api/v1/games/" + gameId + "/me");
        JsonAllowlist.assertOnlyFields(after.body(), MY_GAME_KEYS);
        assertThat(after.json().get("attendanceState").asString()).isEqualTo("READY");
        assertThat(isNullOrMissing(after.json(), "assignment")).isTrue();
        assertThat(after.json().get("feedbackDue").get("matchId").asString()).isEqualTo(firstMatch.toString());
        assertThat(after.json().get("feedbackDue").get("matchNo").asInt()).isEqualTo(firstMatchNo);
    }

    @Test
    @Order(6)
    void guestFeedbackIsAcceptedOnceThenConflicts() throws Exception {
        ObjectNode body = Browser.JSON
                .createObjectNode()
                .put("matchId", firstMatch.toString())
                .put("fit", "ABOUT_RIGHT");

        Browser.Answer first = guest.post("/api/v1/games/" + gameId + "/me/feedback", body);
        Browser.Answer second = guest.post("/api/v1/games/" + gameId + "/me/feedback", body);

        assertThat(first.status()).as(Browser.label(first)).isEqualTo(201);
        assertThat(first.json().toString()).isEqualTo("{\"fit\":\"ABOUT_RIGHT\"}");
        assertThat(second.status()).as(Browser.label(second)).isEqualTo(409);
        assertThat(second.json().get("code").asString()).isEqualTo("STATE_CONFLICT");
    }

    @Test
    @Order(7)
    void suggestionsStillWorkAndNoPlayerIsInTwoUnreleasedMatches() throws Exception {
        Browser.Answer suggestions = host.post(suggestionsPath(), Browser.JSON.createObjectNode());
        assertThat(suggestions.status()).isEqualTo(200);
        assertThat(suggestions.json().get("suggestions").size()).isGreaterThanOrEqualTo(1);

        // A second planned match with four members (not the guest), so the guest stays READY for the later steps.
        secondLineup = new ArrayList<>();
        for (JsonNode player : board().get("players")) {
            UUID id = UUID.fromString(player.get("attendanceId").asString());
            if (!id.equals(guestId) && "READY".equals(player.get("state").asString()) && secondLineup.size() < 4) {
                secondLineup.add(id);
            }
        }
        assertThat(secondLineup).hasSize(4);
        Browser.Answer confirmed =
                host.post(matchesPath(), confirmBody(1, secondLineup.subList(0, 2), secondLineup.subList(2, 4)));
        assertThat(confirmed.status()).as(Browser.label(confirmed)).isEqualTo(201);
        secondMatch = UUID.fromString(confirmed.json().get("matchId").asString());

        Set<UUID> seen = new HashSet<>();
        for (JsonNode court : board().get("courts")) {
            JsonNode match = court.get("match");
            if (match == null || match.isNull()) {
                continue;
            }
            for (UUID id : union(
                    ids(match.get("teams").get("A")), ids(match.get("teams").get("B")))) {
                assertThat(seen.add(id))
                        .as("attendance in two unreleased matches")
                        .isTrue();
            }
        }
        assertThat(seen).hasSize(4);
    }

    // ---- step 5: other callers and the stale confirm (TC-08, TC-09, TC-10) ----

    @Test
    @Order(8)
    void anonymousCallersAreRefusedWith401() throws Exception {
        assertThat(anonymous.get("/api/v1/games/" + gameId + "/me").status()).isEqualTo(401);
        assertThat(anonymous.get(hostPath("/board")).status()).isEqualTo(401);
        assertThat(anonymous
                        .patch(
                                attendancePath(guestId),
                                Browser.JSON.createObjectNode().put("state", "READY"))
                        .status())
                .isEqualTo(401);
        assertThat(anonymous
                        .post(matchesPath(), confirmBody(2, secondLineup.subList(0, 2), secondLineup.subList(2, 4)))
                        .status())
                .isEqualTo(401);
        assertThat(anonymous
                        .patch("/api/v1/host/matches/" + secondMatch + "/start", null)
                        .status())
                .isEqualTo(401);
    }

    @Test
    @Order(9)
    void guestCookieAloneGets401OnHostRoutesAndNothingChanges() throws Exception {
        JsonNode before = withoutAsOf(board());

        assertUnauthorized(guest.get(hostPath("/board")), "board");
        assertUnauthorized(
                guest.patch(
                        attendancePath(guestId), Browser.JSON.createObjectNode().put("state", "LEFT")),
                "approve");
        assertUnauthorized(
                guest.post(matchesPath(), confirmBody(2, secondLineup.subList(0, 2), secondLineup.subList(2, 4))),
                "confirm");
        assertUnauthorized(guest.patch("/api/v1/host/matches/" + secondMatch + "/start", null), "start");
        ObjectNode assess = Browser.JSON
                .createObjectNode()
                .put("attendanceId", guestId.toString())
                .put("band", 1)
                .put("bandStatus", "OBSERVED");
        assertUnauthorized(guest.post(hostPath("/assessments"), assess), "assessment");

        assertThat(withoutAsOf(board())).isEqualTo(before);
    }

    @Test
    @Order(10)
    void anotherSignedInPlayerGets403OnHostRoutesAndSeesOnlyTheirOwnState() throws Exception {
        // A member of this game who is in no match: not the host, not the guest.
        String bystanderEmail = null;
        for (JsonNode player : board().get("players")) {
            UUID id = UUID.fromString(player.get("attendanceId").asString());
            if (memberEmails.containsKey(id)
                    && "READY".equals(player.get("state").asString())
                    && !secondLineup.contains(id)) {
                bystanderEmail = memberEmails.get(id);
                break;
            }
        }
        assertThat(bystanderEmail).as("a READY member outside both matches").isNotNull();
        other.login(bystanderEmail);

        assertForbidden(other.get(hostPath("/board")), "board");
        assertForbidden(
                other.patch(
                        attendancePath(guestId), Browser.JSON.createObjectNode().put("state", "LEFT")),
                "attendance");
        assertForbidden(
                other.post(matchesPath(), confirmBody(2, secondLineup.subList(0, 2), secondLineup.subList(2, 4))),
                "confirm");
        assertForbidden(other.patch("/api/v1/host/matches/" + secondMatch + "/start", null), "start");
        ObjectNode assess = Browser.JSON
                .createObjectNode()
                .put("attendanceId", guestId.toString())
                .put("band", 1)
                .put("bandStatus", "OBSERVED");
        assertForbidden(other.post(hostPath("/assessments"), assess), "assessment");

        Browser.Answer me = other.get("/api/v1/games/" + gameId + "/me");
        assertThat(me.status()).isEqualTo(200);
        JsonAllowlist.assertOnlyFields(me.body(), MY_GAME_KEYS);
        assertThat(me.json().get("attendanceState").asString()).isEqualTo("READY");
        assertThat(isNullOrMissing(me.json(), "assignment")).isTrue();
        assertThat(me.body()).doesNotContain(GUEST_NAME);
    }

    @Test
    @Order(11)
    void staleConfirmIsRefusedWith409AndTheBoardIsUnchanged() throws Exception {
        JsonNode before = withoutAsOf(board());
        // A court 2 lineup that reuses one player who is already in the planned match on court 1.
        List<UUID> fresh = new ArrayList<>();
        for (JsonNode player : board().get("players")) {
            UUID id = UUID.fromString(player.get("attendanceId").asString());
            if ("READY".equals(player.get("state").asString()) && !secondLineup.contains(id) && fresh.size() < 3) {
                fresh.add(id);
            }
        }
        assertThat(fresh).hasSize(3);

        Browser.Answer stale = host.post(
                matchesPath(),
                confirmBody(2, List.of(secondLineup.get(0), fresh.get(0)), List.of(fresh.get(1), fresh.get(2))));

        assertThat(stale.status()).as(Browser.label(stale)).isEqualTo(409);
        assertThat(stale.json().get("code").asString()).isEqualTo("MATCH_CONFLICT");
        assertThat(withoutAsOf(board())).isEqualTo(before);
    }

    // ---- extra: host assessment (TC-11) ----

    @Test
    @Order(12)
    void hostAssessmentShowsOnTheBoardButNeverOnPublicOrGuestPages() throws Exception {
        ObjectNode body = Browser.JSON
                .createObjectNode()
                .put("attendanceId", guestId.toString())
                .put("band", 3)
                .put("bandStatus", "OBSERVED");

        Browser.Answer assessed = host.post(hostPath("/assessments"), body);

        assertThat(assessed.status()).as(Browser.label(assessed)).isEqualTo(201);
        JsonNode guestRow = null;
        for (JsonNode player : board().get("players")) {
            if (guestId.toString().equals(player.get("attendanceId").asString())) {
                guestRow = player;
            }
        }
        assertThat(guestRow).isNotNull();
        assertThat(guestRow.get("band").asInt()).isEqualTo(3);
        assertThat(guestRow.get("bandStatus").asString()).isEqualTo("OBSERVED");

        Browser.Answer publicPage = anonymous.get("/api/v1/public/games/" + publicCode);
        JsonAllowlist.assertOnlyFields(publicPage.body(), PUBLIC_KEYS);
        assertThat(publicPage.body()).doesNotContain("band", "OBSERVED", GUEST_NAME);
        Browser.Answer me = guest.get("/api/v1/games/" + gameId + "/me");
        JsonAllowlist.assertOnlyFields(me.body(), MY_GAME_KEYS);
        assertThat(me.body()).doesNotContain("band", "OBSERVED");
    }

    // ---- helpers ----

    private static void assertForbidden(Browser.Answer answer, String route) {
        assertThat(answer.status()).as(route + " " + Browser.label(answer)).isEqualTo(403);
        assertThat(answer.json()).as(route + " has a JSON error body").isNotNull();
        assertThat(answer.json().get("code").asString())
                .as(route + " error code")
                .isEqualTo("FORBIDDEN");
    }

    private static void assertUnauthorized(Browser.Answer answer, String route) {
        assertThat(answer.status()).as(route + " " + Browser.label(answer)).isEqualTo(401);
    }

    private String hostPath(String suffix) {
        return "/api/v1/host/games/" + gameId + suffix;
    }

    private String attendancePath(UUID attendanceId) {
        return hostPath("/attendance/" + attendanceId);
    }

    private String suggestionsPath() {
        return hostPath("/suggestions");
    }

    private String matchesPath() {
        return hostPath("/matches");
    }

    private JsonNode board() throws Exception {
        Browser.Answer answer = host.get(hostPath("/board"));
        assertThat(answer.status()).as("host board").isEqualTo(200);
        return answer.json();
    }

    private static JsonNode withoutAsOf(JsonNode board) {
        ObjectNode copy = (ObjectNode) board.deepCopy();
        copy.remove("asOf");
        return copy;
    }

    private static UUID attendanceIdOf(JsonNode board, String displayName) {
        for (JsonNode player : board.get("players")) {
            if (displayName.equals(player.get("displayName").asString())) {
                return UUID.fromString(player.get("attendanceId").asString());
            }
        }
        throw new AssertionError("No attendance named " + displayName + " on the board");
    }

    private static JsonNode courtOf(JsonNode board, int courtNo) {
        for (JsonNode court : board.get("courts")) {
            if (court.get("courtNo").asInt() == courtNo) {
                return court;
            }
        }
        throw new AssertionError("No court " + courtNo + " on the board");
    }

    private static List<UUID> ids(JsonNode array) {
        List<UUID> result = new ArrayList<>();
        for (JsonNode id : array) {
            result.add(UUID.fromString(id.asString()));
        }
        return result;
    }

    private static List<UUID> union(List<UUID> a, List<UUID> b) {
        List<UUID> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }

    private static boolean isNullOrMissing(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull();
    }

    private static ObjectNode confirmBody(int courtNo, List<UUID> a, List<UUID> b) {
        ObjectNode body = Browser.JSON.createObjectNode().put("courtNo", courtNo);
        ObjectNode teams = body.putObject("teams");
        ArrayNode teamA = teams.putArray("A");
        a.forEach(id -> teamA.add(id.toString()));
        ArrayNode teamB = teams.putArray("B");
        b.forEach(id -> teamB.add(id.toString()));
        return body;
    }
}
