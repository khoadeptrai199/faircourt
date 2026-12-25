package com.faircourt.playmatch;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.identity.IdentityToken;
import com.faircourt.common.identity.IdentityTokenHeader;
import com.faircourt.common.testsupport.JsonAllowlist;
import com.faircourt.common.testsupport.TestDatabase;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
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
 * {@code GET /api/v1/public/games} and {@code GET /api/v1/public/venues} against PostgreSQL over real HTTP (Game list
 * plan, TC-01 to TC-11). The clock is fixed at 2026-12-01 09:00 Ho Chi Minh City time. Coordinates are test data only.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.clean-disabled=false")
class PublicGameListIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final ZoneId HCM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Instant NOW = Instant.parse("2026-12-01T02:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    private static final UUID HOST = UUID.randomUUID();

    private static final Set<String> LIST_FIELDS = Set.of(
            "games",
            "more",
            "games[].publicCode",
            "games[].title",
            "games[].venue",
            "games[].venue.name",
            "games[].venue.area",
            "games[].venue.address",
            "games[].venue.latitude",
            "games[].venue.longitude",
            "games[].startsAt",
            "games[].endsAt",
            "games[].courtCount",
            "games[].matchFormat",
            "games[].minSets",
            "games[].pricePerPerson",
            "games[].pricePerPerson.male",
            "games[].pricePerPerson.male.minVnd",
            "games[].pricePerPerson.male.maxVnd",
            "games[].pricePerPerson.female",
            "games[].pricePerPerson.female.minVnd",
            "games[].pricePerPerson.female.maxVnd");

    private static final Set<String> VENUE_FIELDS = Set.of(
            "venues",
            "areas",
            "venues[].venueId",
            "venues[].name",
            "venues[].area",
            "venues[].address",
            "venues[].latitude",
            "venues[].longitude");

    @TestConfiguration
    static class ClockOverride {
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
    private UUID v1;
    private UUID v2;
    private UUID v3;

    @BeforeEach
    void reset() {
        TestDatabase.reset(jdbc, flyway);
        v1 = insertVenue("Venue One", "District 1", "1 Test Street", 10.776, 106.700, true);
        v2 = insertVenue("Venue Two", "Bình Thạnh", "2 Test Street", 10.804, 106.714, true);
        v3 = insertVenue("Venue Three", "District 3", "3 Test Street", 10.780, 106.690, false);
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    private UUID insertVenue(String name, String area, String address, double lat, double lon, boolean active) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO venue (id, name, address, area, latitude, longitude, active)
                VALUES (:id, :name, :address, :area, :lat, :lon, :active)""")
                .param("id", id)
                .param("name", name)
                .param("address", address)
                .param("area", area)
                .param("lat", lat)
                .param("lon", lon)
                .param("active", active)
                .update();
        return id;
    }

    private static Instant at(int dayOffset, int hour, int minute) {
        return TODAY.plusDays(dayOffset).atTime(hour, minute).atZone(HCM).toInstant();
    }

    private record Price(Integer maleMin, Integer maleMax, Integer femaleMin, Integer femaleMax) {
        static final Price NONE = new Price(null, null, null, null);
    }

    private void insertGame(
            String code,
            UUID venue,
            String visibility,
            String state,
            String format,
            Instant startsAt,
            Instant endsAt,
            Price price) {
        jdbc.sql("""
                INSERT INTO game (id, public_code, host_user_id, title, venue, starts_at, ends_at, court_count,
                  state, match_format, min_sets, price_male_min_vnd, price_male_max_vnd,
                  price_female_min_vnd, price_female_max_vnd, venue_id, visibility)
                VALUES (:id, :code, :host, 'Test game', 'Test venue', :startsAt, :endsAt, 2,
                  :state, :format, 6, :maleMin, :maleMax, :femaleMin, :femaleMax, :venue, :visibility)""")
                .param("id", UUID.randomUUID())
                .param("code", code)
                .param("host", HOST)
                .param("startsAt", OffsetDateTime.ofInstant(startsAt, ZoneOffset.UTC))
                .param("endsAt", OffsetDateTime.ofInstant(endsAt, ZoneOffset.UTC))
                .param("state", state)
                .param("format", format)
                .param("maleMin", price.maleMin())
                .param("maleMax", price.maleMax())
                .param("femaleMin", price.femaleMin())
                .param("femaleMax", price.femaleMax())
                .param("venue", venue)
                .param("visibility", visibility)
                .update();
    }

    /** A listed, open doubles game at V1 without a price. */
    private void listed(String code, Instant startsAt, Instant endsAt) {
        insertGame(code, v1, "EVERYONE", "OPEN", "DOUBLES", startsAt, endsAt, Price.NONE);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    /** {@code GET /api/v1/public/games} with the given name/value pairs, URL-encoded. */
    private HttpResponse<String> list(String... nameValuePairs) throws Exception {
        StringBuilder path = new StringBuilder("/api/v1/public/games");
        for (int i = 0; i < nameValuePairs.length; i += 2) {
            path.append(i == 0 ? '?' : '&')
                    .append(nameValuePairs[i])
                    .append('=')
                    .append(URLEncoder.encode(nameValuePairs[i + 1], StandardCharsets.UTF_8));
        }
        return get(path.toString());
    }

    private static List<String> codes(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        List<String> codes = new ArrayList<>();
        for (JsonNode game : JSON.readTree(response.body()).get("games")) {
            codes.add(game.get("publicCode").asString());
        }
        return codes;
    }

    private void windowGames() {
        listed("RUNNING1", at(0, 7, 0), at(0, 10, 0));
        listed("TODAY18", at(0, 18, 0), at(0, 20, 0));
        listed("TOMORROW", at(1, 18, 0), at(1, 20, 0));
        listed("DAY8", at(8, 18, 0), at(8, 20, 0));
    }

    // ---- TC-01 -----------------------------------------------------------------------------------------------

    @Test
    void onlyListedOpenGamesThatHaveNotEndedAreReturned() throws Exception {
        listed("LISTED01", at(0, 18, 0), at(0, 20, 0));
        insertGame("UNLISTED", v1, "LINK_ONLY", "OPEN", "DOUBLES", at(0, 18, 0), at(0, 20, 0), Price.NONE);
        insertGame("CLOSED01", v1, "EVERYONE", "CLOSED", "DOUBLES", at(0, 18, 0), at(0, 20, 0), Price.NONE);
        listed("ENDED001", at(-1, 18, 0), at(-1, 20, 0));

        HttpResponse<String> response = list();

        assertThat(codes(response)).containsExactly("LISTED01");
        assertThat(JSON.readTree(response.body()).get("more").asBoolean()).isFalse();
    }

    @Test
    void aListedGameAtAnInactiveVenueIsNotReturned() throws Exception {
        listed("ACTIVE01", at(0, 18, 0), at(0, 20, 0));
        insertGame("INACT001", v3, "EVERYONE", "OPEN", "DOUBLES", at(0, 18, 0), at(0, 20, 0), Price.NONE);

        HttpResponse<String> response = list();

        assertThat(codes(response)).containsExactly("ACTIVE01");
    }

    // ---- TC-02 to TC-07 ----------------------------------------------------------------------------------------

    @Test
    void withoutADayTheNextSevenDaysAreShownIncludingARunningGameInTimeOrder() throws Exception {
        windowGames();

        assertThat(codes(list())).containsExactly("RUNNING1", "TODAY18", "TOMORROW");
    }

    @Test
    void aDayShowsOnlyThatDaysGames() throws Exception {
        windowGames();

        assertThat(codes(list("date", "2026-12-02"))).containsExactly("TOMORROW");
    }

    @Test
    void aStartTimeKeepsOnlyGamesStartingAtOrAfterIt() throws Exception {
        windowGames();

        assertThat(codes(list("date", "2026-12-01", "from", "12:00"))).containsExactly("TODAY18");
        assertThat(codes(list("date", "2026-12-01"))).containsExactly("RUNNING1", "TODAY18");
    }

    @Test
    void areasFilterByTheVenuesArea() throws Exception {
        listed("AT1", at(0, 18, 0), at(0, 20, 0));
        insertGame("AT2", v2, "EVERYONE", "OPEN", "DOUBLES", at(0, 19, 0), at(0, 21, 0), Price.NONE);

        assertThat(codes(list("area", "District 1"))).containsExactly("AT1");
        assertThat(codes(list("area", "District 1", "area", "Bình Thạnh"))).containsExactly("AT1", "AT2");
    }

    @Test
    void formatFiltersSinglesAndDoubles() throws Exception {
        insertGame("SINGLES1", v1, "EVERYONE", "OPEN", "SINGLES", at(0, 18, 0), at(0, 20, 0), Price.NONE);
        insertGame("DOUBLES1", v1, "EVERYONE", "OPEN", "DOUBLES", at(0, 19, 0), at(0, 21, 0), Price.NONE);

        assertThat(codes(list("format", "SINGLES"))).containsExactly("SINGLES1");
        assertThat(codes(list("format", "DOUBLES"))).containsExactly("DOUBLES1");
    }

    @Test
    void maxPriceKeepsGamesWithoutAPriceAndGamesWhereEitherLinesLowerBoundFits() throws Exception {
        insertGame("NOPRICE1", v1, "EVERYONE", "OPEN", "DOUBLES", at(0, 18, 0), at(0, 20, 0), Price.NONE);
        insertGame(
                "MIDPRICE",
                v1,
                "EVERYONE",
                "OPEN",
                "DOUBLES",
                at(0, 19, 0),
                at(0, 21, 0),
                new Price(75000, 85000, 65000, 75000));
        insertGame(
                "HIGHPRIC",
                v1,
                "EVERYONE",
                "OPEN",
                "DOUBLES",
                at(0, 20, 0),
                at(0, 22, 0),
                new Price(120000, 150000, 110000, 140000));

        assertThat(codes(list("maxPriceVnd", "70000"))).containsExactly("NOPRICE1", "MIDPRICE");
    }

    // ---- TC-08 -----------------------------------------------------------------------------------------------

    @Test
    void atMostOneHundredGamesAreReturnedAndMoreIsTrueOrderedByStartThenCode() throws Exception {
        for (int i = 0; i < 101; i++) {
            listed(String.format("CODE%03d", 100 - i), at(1, 18, 0), at(1, 20, 0));
        }

        HttpResponse<String> response = list();

        List<String> codes = codes(response);
        assertThat(codes).hasSize(100);
        assertThat(codes.getFirst()).isEqualTo("CODE000");
        assertThat(codes).isSorted();
        assertThat(JSON.readTree(response.body()).get("more").asBoolean()).isTrue();
    }

    // ---- TC-09, TC-10 ------------------------------------------------------------------------------------------

    @Test
    void theListAndVenueAnswersCarryOnlyAllowlistedFields() throws Exception {
        listed("LISTED01", at(0, 18, 0), at(0, 20, 0));
        insertGame(
                "PRICED01",
                v2,
                "EVERYONE",
                "OPEN",
                "DOUBLES",
                at(0, 19, 0),
                at(0, 21, 0),
                new Price(75000, 85000, 65000, 75000));
        jdbc.sql("""
                INSERT INTO attendance (id, game_id, player_id, display_name, state)
                SELECT :id, id, :player, 'Secret Name', 'READY' FROM game WHERE public_code = 'LISTED01'""")
                .param("id", UUID.randomUUID())
                .param("player", UUID.randomUUID())
                .update();

        HttpResponse<String> games = list();
        HttpResponse<String> venues = get("/api/v1/public/venues");

        assertThat(games.statusCode()).as(games.body()).isEqualTo(200);
        assertThat(venues.statusCode()).as(venues.body()).isEqualTo(200);
        JsonAllowlist.assertOnlyFields(games.body(), LIST_FIELDS.toArray(String[]::new));
        JsonAllowlist.assertOnlyFields(venues.body(), VENUE_FIELDS.toArray(String[]::new));
        assertThat(games.body()).doesNotContain("Secret Name", HOST.toString(), "gameId");
        JsonNode first = JSON.readTree(games.body()).get("games").get(0);
        assertThat(first.get("venue").get("name").asString()).isEqualTo("Venue One");
        assertThat(first.get("venue").get("latitude").asDouble()).isEqualTo(10.776);
        assertThat(first.get("pricePerPerson").isNull()).isTrue();
    }

    @Test
    void venuesAreTheActiveOnesByNameWithSortedDistinctAreas() throws Exception {
        HttpResponse<String> response = get("/api/v1/public/venues");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode body = JSON.readTree(response.body());
        List<String> names = new ArrayList<>();
        for (JsonNode venue : body.get("venues")) {
            names.add(venue.get("name").asString());
        }
        List<String> areas = new ArrayList<>();
        for (JsonNode area : body.get("areas")) {
            areas.add(area.asString());
        }
        assertThat(names).containsExactly("Venue One", "Venue Two");
        assertThat(body.get("venues").get(0).get("venueId").asString()).isEqualTo(v1.toString());
        assertThat(names).doesNotContain("Venue Three");
        assertThat(v3).isNotNull();
        assertThat(areas).containsExactly("Bình Thạnh", "District 1");
    }

    // ---- TC-11 -----------------------------------------------------------------------------------------------

    @Test
    void badQueryParametersAre400ValidationFailed() throws Exception {
        listed("LISTED01", at(0, 18, 0), at(0, 20, 0));
        List<String[]> bad = new ArrayList<>();
        bad.add(new String[] {"date", "2026-13-01"});
        bad.add(new String[] {"date", "2026-12-15"});
        bad.add(new String[] {"date", "2026-11-30"});
        bad.add(new String[] {"date", "tomorrow"});
        bad.add(new String[] {"date", "2026-12-01", "from", "25:00"});
        bad.add(new String[] {"from", "12:00"});
        bad.add(new String[] {"format", "TRIPLES"});
        bad.add(new String[] {"maxPriceVnd", "-1"});
        bad.add(new String[] {"maxPriceVnd", "10000001"});
        bad.add(new String[] {"maxPriceVnd", "cheap"});
        String[] eleven = new String[22];
        for (int i = 0; i < 11; i++) {
            eleven[2 * i] = "area";
            eleven[2 * i + 1] = "Area " + i;
        }
        bad.add(eleven);
        bad.add(new String[] {"area", "a".repeat(61)});

        for (String[] pairs : bad) {
            HttpResponse<String> response = list(pairs);

            assertThat(response.statusCode())
                    .as(String.join(",", pairs) + ": " + response.body())
                    .isEqualTo(400);
            assertThat(response.body()).contains("\"code\":\"VALIDATION_FAILED\"", "\"requestId\"");
        }
    }

    @Test
    void theLastAllowedDayAndTheLargestPriceAreAccepted() throws Exception {
        assertThat(list("date", "2026-12-14").statusCode()).isEqualTo(200);
        assertThat(list("maxPriceVnd", "10000000").statusCode()).isEqualTo(200);
        assertThat(list("area", "a".repeat(60)).statusCode()).isEqualTo(200);
    }

    // ---- Game visibility TC-01 to TC-09 --------------------------------------------------------------------------

    private static final String SECRET = System.getenv("INTERNAL_TOKEN_SECRET");
    private static final String LIST_PATH = "/api/v1/public/games";
    private static final UUID MEMBER = UUID.randomUUID();

    private static String tokenFor(UUID user) {
        // The service runs on the fixed test clock, so the token is issued with the same clock.
        return new IdentityToken(SECRET, Clock.fixed(NOW, ZoneOffset.UTC))
                .issue(user, "playmatch-service", "GET", LIST_PATH);
    }

    private HttpResponse<String> getWithToken(String path, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) {
            request.header(IdentityTokenHeader.NAME, token);
        }
        return http.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> listAs(UUID user, String... nameValuePairs) throws Exception {
        StringBuilder path = new StringBuilder(LIST_PATH);
        for (int i = 0; i < nameValuePairs.length; i += 2) {
            path.append(i == 0 ? '?' : '&')
                    .append(nameValuePairs[i])
                    .append('=')
                    .append(URLEncoder.encode(nameValuePairs[i + 1], StandardCharsets.UTF_8));
        }
        return getWithToken(path.toString(), user == null ? null : tokenFor(user));
    }

    private void open(
            String code, UUID venue, String level, String format, Instant startsAt, Instant endsAt, Price price) {
        insertGame(code, venue, level, "OPEN", format, startsAt, endsAt, price);
    }

    /** The shared fixture: one open game per level today 18:00 at Venue One, plus closed ones. */
    private void levelFixture() {
        open("EVERY001", v1, "EVERYONE", "DOUBLES", at(0, 18, 0), at(0, 20, 0), Price.NONE);
        open("SIGNED01", v1, "SIGNED_IN", "DOUBLES", at(0, 18, 0), at(0, 20, 0), Price.NONE);
        open("LINKONLY", v1, "LINK_ONLY", "DOUBLES", at(0, 18, 0), at(0, 20, 0), Price.NONE);
        insertGame("CLOSEDE1", v1, "EVERYONE", "CLOSED", "DOUBLES", at(0, 18, 0), at(0, 20, 0), Price.NONE);
        insertGame("CLOSEDS1", v1, "SIGNED_IN", "CLOSED", "DOUBLES", at(0, 18, 0), at(0, 20, 0), Price.NONE);
    }

    @Test
    void anonymousSeesOnlyEveryoneGames() throws Exception {
        levelFixture();

        HttpResponse<String> response = listAs(null);

        assertThat(codes(response)).containsExactly("EVERY001");
        assertThat(JSON.readTree(response.body()).get("more").asBoolean()).isFalse();
    }

    @Test
    void aSignedInAccountSeesEveryoneAndSignedInGamesButNeverLinkOnly() throws Exception {
        levelFixture();

        assertThat(codes(listAs(MEMBER))).containsExactly("EVERY001", "SIGNED01");
    }

    @Test
    void theHostOfASignedInAndALinkOnlyGameDoesNotSeeTheLinkOnlyGameInFindAGame() throws Exception {
        levelFixture();

        assertThat(codes(listAs(HOST))).containsExactly("EVERY001", "SIGNED01");
    }

    @Test
    void everyFilterAppliesToBothCallersAndTheAnonymousAnswerIsTheAccountAnswerWithoutSignedInGames() throws Exception {
        open("SIGNED02", v1, "SIGNED_IN", "SINGLES", at(1, 18, 0), at(1, 20, 0), new Price(50000, 50000, null, null));
        open("EVERY002", v2, "EVERYONE", "DOUBLES", at(1, 19, 0), at(1, 21, 0), Price.NONE);
        String tomorrow = TODAY.plusDays(1).toString();
        List<String[]> filters = List.of(
                new String[] {"area", "District 1"},
                new String[] {"format", "SINGLES"},
                new String[] {"date", tomorrow},
                new String[] {"date", tomorrow, "from", "17:00"},
                new String[] {"maxPriceVnd", "60000"});

        for (String[] filter : filters) {
            List<String> anonymous = codes(listAs(null, filter));
            List<String> accountWithoutSignedIn = new ArrayList<>(codes(listAs(MEMBER, filter)));
            accountWithoutSignedIn.remove("SIGNED02");

            assertThat(anonymous).as(String.join(",", filter)).isEqualTo(accountWithoutSignedIn);
        }
        assertThat(codes(listAs(null, "area", "District 1"))).isEmpty();
        assertThat(codes(listAs(MEMBER, "area", "District 1"))).containsExactly("SIGNED02");
        assertThat(codes(listAs(null, "format", "SINGLES"))).isEmpty();
        assertThat(codes(listAs(MEMBER, "format", "SINGLES"))).containsExactly("SIGNED02");
        assertThat(codes(listAs(null, "maxPriceVnd", "60000"))).containsExactly("EVERY002");
        assertThat(codes(listAs(MEMBER, "maxPriceVnd", "60000"))).containsExactly("SIGNED02", "EVERY002");
    }

    @Test
    void theHundredGameCapAndMoreAreCountedAfterTheLevelFilter() throws Exception {
        for (int i = 0; i < 100; i++) {
            open(String.format("SGN%03d", i), v1, "SIGNED_IN", "DOUBLES", at(1, 8, 0), at(1, 9, 0), Price.NONE);
        }
        open("EVERY001", v1, "EVERYONE", "DOUBLES", at(1, 20, 0), at(1, 21, 0), Price.NONE);

        HttpResponse<String> anonymous = listAs(null);
        HttpResponse<String> account = listAs(MEMBER);

        assertThat(codes(anonymous)).containsExactly("EVERY001");
        assertThat(JSON.readTree(anonymous.body()).get("more").asBoolean()).isFalse();
        assertThat(codes(account)).hasSize(101 - 1).doesNotContain("EVERY001");
        assertThat(JSON.readTree(account.body()).get("more").asBoolean()).isTrue();
    }

    @Test
    void closedEndedAndInactiveVenueGamesAreInNeitherAnswerAtAnyLevel() throws Exception {
        levelFixture();
        open("ENDEDEV1", v1, "EVERYONE", "DOUBLES", at(-1, 18, 0), at(-1, 20, 0), Price.NONE);
        open("INACTEV1", v3, "EVERYONE", "DOUBLES", at(0, 18, 0), at(0, 20, 0), Price.NONE);

        for (HttpResponse<String> response : List.of(listAs(null), listAs(MEMBER))) {
            assertThat(codes(response)).doesNotContain("CLOSEDE1", "CLOSEDS1", "ENDEDEV1", "INACTEV1");
        }
    }

    @Test
    void bothAnswersCarryOnlyTheUnchangedFieldsAndNoLevelIdOrHost() throws Exception {
        open("EVERY001", v1, "EVERYONE", "DOUBLES", at(0, 18, 0), at(0, 20, 0), new Price(75000, 85000, null, null));
        open("SIGNED01", v1, "SIGNED_IN", "DOUBLES", at(0, 19, 0), at(0, 21, 0), new Price(75000, 85000, 65000, 75000));

        for (HttpResponse<String> response : List.of(listAs(null), listAs(MEMBER))) {
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            JsonAllowlist.assertOnlyFields(response.body(), LIST_FIELDS.toArray(String[]::new));
            assertThat(response.body())
                    .doesNotContain("visibility", "SIGNED_IN", "LINK_ONLY", "gameId", "hostUserId", HOST.toString());
        }
    }

    @Test
    void theVenueRouteIgnoresTheTokenAndHoldsNoGameData() throws Exception {
        levelFixture();

        HttpResponse<String> anonymous = getWithToken("/api/v1/public/venues", null);
        HttpResponse<String> account = getWithToken("/api/v1/public/venues", tokenFor(MEMBER));

        assertThat(anonymous.statusCode()).isEqualTo(200);
        assertThat(account.statusCode()).isEqualTo(200);
        assertThat(account.body()).isEqualTo(anonymous.body());
        JsonAllowlist.assertOnlyFields(anonymous.body(), VENUE_FIELDS.toArray(String[]::new));
        assertThat(anonymous.body()).doesNotContain("EVERY001", "SIGNED01", "LINKONLY", "Test game");
    }

    @Test
    void noAnonymousAnswerContainsASignedInOrLinkOnlyGameOrItsTitle() throws Exception {
        levelFixture();
        jdbc.sql("UPDATE game SET title = 'Hidden signed title' WHERE public_code = 'SIGNED01'")
                .update();
        jdbc.sql("UPDATE game SET title = 'Hidden link title' WHERE public_code = 'LINKONLY'")
                .update();
        List<HttpResponse<String>> answers = new ArrayList<>(List.of(
                listAs(null),
                listAs(null, "area", "District 1"),
                listAs(null, "format", "DOUBLES"),
                listAs(null, "date", TODAY.toString()),
                listAs(null, "date", TODAY.toString(), "from", "17:00"),
                listAs(null, "maxPriceVnd", "60000"),
                getWithToken("/api/v1/public/venues", null)));

        for (HttpResponse<String> response : answers) {
            assertThat(response.body())
                    .doesNotContain("SIGNED01", "LINKONLY", "Hidden signed title", "Hidden link title");
        }
    }
}
