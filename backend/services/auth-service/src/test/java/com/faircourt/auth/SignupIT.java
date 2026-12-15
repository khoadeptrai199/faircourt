package com.faircourt.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.auth.signup.SignupRequestCleanup;
import com.faircourt.common.testsupport.JsonAllowlist;
import com.faircourt.common.testsupport.TestDatabase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Public signup, auth-service side (Public signup design 3 to 5 and 8; TC-01 to TC-24, TC-27, TC-28): over real HTTP
 * against PostgreSQL, mail recorded by {@link TestMailConfig}, player-service replaced by a JDK HTTP stub.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.flyway.clean-disabled=false", "faircourt.signup.enabled=true"})
@Import(TestMailConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class SignupIT {

    private static final SignupPlayerStub PLAYER = new SignupPlayerStub();

    @DynamicPropertySource
    static void playerServiceIsTheStub(DynamicPropertyRegistry registry) {
        registry.add("faircourt.services.player-url", PLAYER::url);
    }

    private static final String NEW_EMAIL = "new-1@faircourt.local";
    private static final String PASSWORD = "a brand new passphrase";
    private static final String CONSENTS = "[{\"purpose\":\"ACCOUNT\",\"textVersion\":\"ACCOUNT-draft-2026-12-15\"},"
            + "{\"purpose\":\"PLAY\",\"textVersion\":\"PLAY-draft-2026-12-15\"}]";
    private static final Pattern CODE = Pattern.compile("code to create an account is (\\d{8})\\.");

    @Autowired
    Flyway flyway;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    TestMailConfig.RecordingMailSender mail;

    @Autowired
    TestMailConfig.MovableClock clock;

    @Autowired
    SignupRequestCleanup cleanup;

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void reset() {
        TestDatabase.reset(jdbc, flyway);
        mail.clear();
        PLAYER.reset();
        clock.sync();
    }

    // ---- helpers ----

    private HttpResponse<String> post(String path, String json) throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> codeRequest(String email) throws Exception {
        return post("/api/v1/auth/signup/code", "{\"email\":\"" + email + "\"}");
    }

    private HttpResponse<String> finish(String email, String code, String password, String name, String consents)
            throws Exception {
        return post(
                "/api/v1/auth/signup",
                "{\"email\":\"" + email + "\",\"code\":\"" + code + "\",\"password\":\"" + password
                        + "\",\"displayName\":\"" + name + "\",\"consents\":" + consents + "}");
    }

    private HttpResponse<String> finish(String email, String code) throws Exception {
        return finish(email, code, PASSWORD, "Lan", CONSENTS);
    }

    private HttpResponse<String> verify(String email, String password) throws Exception {
        return post("/internal/v1/auth/verify", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    /** The code in the newest mail. */
    private String lastCode() {
        SimpleMailMessage message = mail.sent.get(mail.sent.size() - 1);
        Matcher m = CODE.matcher(message.getText());
        assertThat(m.find()).as(message.getText()).isTrue();
        return m.group(1);
    }

    private static String other(String code) {
        return code.equals("00000000") ? "11111111" : "00000000";
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of()
                .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    /** app_user, consent_record, signup_request, total failed attempts and player stub calls, for "unchanged" checks. */
    private List<Long> snapshot() {
        return List.of(
                count("app_user"),
                count("consent_record"),
                count("signup_request"),
                jdbc.sql("SELECT coalesce(sum(failed_attempts), 0) FROM signup_request")
                        .query(Long.class)
                        .single(),
                (long) PLAYER.bodies.size());
    }

    private void insertAccount(String email, String password) {
        jdbc.sql("INSERT INTO app_user (id, email, password_hash) VALUES (:id, :email, :hash)")
                .param("id", UUID.randomUUID())
                .param("email", email)
                .param("hash", passwordEncoder.encode(password))
                .update();
        clock.sync();
    }

    private static String sameWithoutRequestId(String body) {
        return body.replaceAll("\"requestId\":\"[^\"]*\"", "");
    }

    private String requestAndGetCode(String email) throws Exception {
        assertThat(codeRequest(email).statusCode()).isEqualTo(202);
        return lastCode();
    }

    private interface Call {
        void run() throws Exception;
    }

    private static long best(Call call) throws Exception {
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 3; i++) {
            long start = System.nanoTime();
            call.run();
            best = Math.min(best, System.nanoTime() - start);
        }
        return best;
    }

    // ---- asking for a code ----

    @Test
    void aNewEmailGetsARowWithOnlyHashesAndACodeMail() throws Exception {
        long users = count("app_user");

        HttpResponse<String> response = codeRequest("New-1@FairCourt.local ");

        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(response.body()).isEqualTo("{}");
        JsonAllowlist.assertOnlyFields(response.body());
        assertThat(count("signup_request")).isEqualTo(1);
        Map<String, Object> row =
                jdbc.sql("SELECT * FROM signup_request").query().singleRow();
        assertThat(row.get("email_hash")).isEqualTo(sha256(NEW_EMAIL));
        assertThat((String) row.get("code_hash")).startsWith("{bcrypt}");
        assertThat(row.get("consumed_at")).isNull();
        OffsetDateTime created = jdbc.sql("SELECT created_at FROM signup_request")
                .query(OffsetDateTime.class)
                .single();
        OffsetDateTime expires = jdbc.sql("SELECT expires_at FROM signup_request")
                .query(OffsetDateTime.class)
                .single();
        assertThat(Duration.between(created, expires)).isEqualTo(Duration.ofMinutes(10));
        assertThat(mail.sent).hasSize(1);
        SimpleMailMessage message = mail.sent.get(0);
        assertThat(message.getTo()).containsExactly(NEW_EMAIL);
        assertThat(message.getSubject()).isEqualTo("Your FairCourt code");
        assertThat(message.getText())
                .isEqualTo("Your FairCourt code to create an account is " + lastCode()
                        + ". It is valid for 10 minutes. If you did not ask for it, ignore this mail.");
        assertThat(count("app_user")).isEqualTo(users);
    }

    @Test
    void anEmailWithAnAccountGetsTheSameAnswerAndTheAlreadyHaveOneMail() throws Exception {
        insertAccount("member-1@faircourt.local", "old password of the member");
        Map<String, Object> before = jdbc.sql("SELECT password_hash, password_changed_at FROM app_user")
                .query()
                .singleRow();
        HttpResponse<String> fresh = codeRequest(NEW_EMAIL);
        mail.sent.clear();

        HttpResponse<String> existing = codeRequest("member-1@faircourt.local");

        assertThat(existing.statusCode()).isEqualTo(202);
        assertThat(existing.body()).isEqualTo(fresh.body());
        assertThat(jdbc.sql("SELECT count(*) FROM signup_request WHERE code_hash IS NULL")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        assertThat(mail.sent).hasSize(1);
        SimpleMailMessage message = mail.sent.get(0);
        assertThat(message.getSubject()).isEqualTo("Your FairCourt account");
        assertThat(message.getText())
                .isEqualTo("Someone asked to create a FairCourt account with this email address, but you already have"
                        + " one. Sign in with your password, or choose \"Forgot password?\" on the sign-in page. If"
                        + " this was not you, ignore this mail.");
        assertThat(message.getText()).doesNotContainPattern("\\d{8}");
        assertThat(jdbc.sql("SELECT password_hash, password_changed_at FROM app_user")
                        .query()
                        .singleRow())
                .isEqualTo(before);
    }

    @Test
    void newAndExistingEmailsPayForTheSameWork() throws Exception {
        for (int i = 0; i < 3; i++) {
            insertAccount("existing-" + i + "@faircourt.local", "some password " + i + " here");
        }
        codeRequest("warm-up@faircourt.local");
        int[] n = {0};

        long fresh = best(() -> codeRequest("fresh-" + n[0]++ + "@faircourt.local"));
        n[0] = 0;
        long existing = best(() -> codeRequest("existing-" + n[0]++ + "@faircourt.local"));

        // BCrypt takes tens of milliseconds; a skipped hash would take a few. Not a precise timing test.
        assertThat(fresh).as("a new email must not answer much faster").isGreaterThan(existing / 3);
        assertThat(existing).as("an existing email must not answer much faster").isGreaterThan(fresh / 3);
    }

    @Test
    void aBrokenMailServerStillGets202AndTheLogHoldsOnlyTheErrorType(CapturedOutput output) throws Exception {
        mail.failing = true;

        HttpResponse<String> response = codeRequest(NEW_EMAIL);

        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(response.body()).isEqualTo("{}");
        assertThat(count("signup_request")).isEqualTo(1);
        assertThat(output.getAll()).contains("Could not send a signup mail: MailSendException");
        assertThat(output.getAll()).doesNotContain(NEW_EMAIL);
    }

    @Test
    void badEmailsAreRefusedBeforeAnyRowOrMail() throws Exception {
        String[] bad = {
            "a@b.co\\r\\nBcc: x@y.z", "no-at-sign", "a@b", "a b@c.de", "a".repeat(250) + "@b.co", "@b.co", "a@.co"
        };
        for (String email : bad) {
            HttpResponse<String> response = codeRequest(email);
            assertThat(response.statusCode()).as(email).isEqualTo(400);
            assertThat(response.body()).contains("\"code\":\"VALIDATION_FAILED\"");
        }

        assertThat(count("signup_request")).isZero();
        assertThat(mail.sent).isEmpty();
    }

    @Test
    void onlyOneCodePerMinuteAndANewerCodeCancelsTheOlderOne() throws Exception {
        codeRequest(NEW_EMAIL);
        clock.advance(Duration.ofSeconds(5));
        HttpResponse<String> second = codeRequest(NEW_EMAIL);

        assertThat(second.statusCode()).isEqualTo(202);
        assertThat(count("signup_request")).isEqualTo(1);
        assertThat(mail.sent).hasSize(1);

        clock.advance(Duration.ofSeconds(61));
        HttpResponse<String> third = codeRequest(NEW_EMAIL);

        assertThat(third.statusCode()).isEqualTo(202);
        assertThat(count("signup_request")).isEqualTo(2);
        assertThat(mail.sent).hasSize(2);
        assertThat(jdbc.sql("SELECT count(*) FROM signup_request WHERE consumed_at IS NULL")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void threeCodesPerHourForNewAndExistingEmailsAlike() throws Exception {
        insertAccount("member-1@faircourt.local", "old password of the member");

        for (String email : List.of(NEW_EMAIL, "member-1@faircourt.local")) {
            mail.sent.clear();
            long rowsBefore = count("signup_request");
            for (int i = 0; i < 3; i++) {
                clock.advance(Duration.ofSeconds(61));
                assertThat(codeRequest(email).statusCode()).isEqualTo(202);
            }
            assertThat(mail.sent).as(email).hasSize(3);
            clock.advance(Duration.ofSeconds(61));

            HttpResponse<String> fourth = codeRequest(email);

            assertThat(fourth.statusCode()).isEqualTo(202);
            assertThat(fourth.body()).isEqualTo("{}");
            assertThat(mail.sent).as("4th request within one hour: no mail").hasSize(3);
            assertThat(count("signup_request")).isEqualTo(rowsBefore + 3);

            clock.advance(Duration.ofHours(1));
            codeRequest(email);
            assertThat(mail.sent).as("allowed again after the hour").hasSize(4);
        }
    }

    @Test
    void tenParallelRequestsForOneEmailMakeOneRowAndOneMail() throws Exception {
        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return codeRequest(NEW_EMAIL).statusCode();
            }));
        }
        start.countDown();
        for (Future<Integer> result : results) {
            assertThat(result.get(60, TimeUnit.SECONDS)).isEqualTo(202);
        }
        pool.shutdown();

        assertThat(count("signup_request")).isEqualTo(1);
        assertThat(mail.sent).hasSize(1);
    }

    @Test
    void rowsOlderThan24HoursAreDeletedAtTheNextCodeRequest() throws Exception {
        OffsetDateTime now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        insertRow("1".repeat(64), now.minusHours(25));
        insertRow("2".repeat(64), now.minusHours(23));

        codeRequest(NEW_EMAIL);

        assertThat(jdbc.sql("SELECT count(*) FROM signup_request WHERE email_hash = :h")
                        .param("h", "1".repeat(64))
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM signup_request WHERE email_hash = :h")
                        .param("h", "2".repeat(64))
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void theHourlyCleanupDeletesRowsOlderThan24HoursUsingTheClock() {
        OffsetDateTime now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        insertRow("3".repeat(64), now.minusHours(25));
        insertRow("4".repeat(64), now.minusHours(23));

        cleanup.run();

        assertThat(count("signup_request")).isEqualTo(1);

        clock.advance(Duration.ofHours(2));
        cleanup.run();

        assertThat(count("signup_request")).isZero();
    }

    private void insertRow(String emailHash, OffsetDateTime created) {
        jdbc.sql("""
				INSERT INTO signup_request (id, email_hash, code_hash, created_at, expires_at)
				VALUES (:id, :h, 'x', :created, :expires)""")
                .param("id", UUID.randomUUID())
                .param("h", emailHash)
                .param("created", created)
                .param("expires", created.plusMinutes(10))
                .update();
    }

    // ---- finishing ----

    @Test
    void aRightCodeCreatesTheProfileTheAccountAndTheConsentRecords() throws Exception {
        String code = requestAndGetCode(NEW_EMAIL);
        HttpResponse<String> response = finish("New-1@FairCourt.local", code);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(response.body()).isEqualTo("{}");
        JsonAllowlist.assertOnlyFields(response.body());
        assertThat(response.headers().allValues("Set-Cookie")).isEmpty();
        assertThat(count("app_user")).isEqualTo(1);
        Map<String, Object> user = jdbc.sql("SELECT * FROM app_user").query().singleRow();
        assertThat(user.get("email")).isEqualTo(NEW_EMAIL);
        assertThat((String) user.get("password_hash")).startsWith("{bcrypt}");
        UUID userId = (UUID) user.get("id");
        assertThat(userId)
                .isEqualTo(jdbc.sql("SELECT planned_user_id FROM signup_request")
                        .query(UUID.class)
                        .single());
        List<Map<String, Object>> consents = jdbc.sql(
                        "SELECT purpose, text_version, accepted_at, user_id" + " FROM consent_record ORDER BY purpose")
                .query()
                .listOfRows();
        assertThat(consents).hasSize(2);
        assertThat(consents.get(0))
                .containsEntry("purpose", "ACCOUNT")
                .containsEntry("text_version", "ACCOUNT-draft-2026-12-15");
        assertThat(consents.get(1))
                .containsEntry("purpose", "PLAY")
                .containsEntry("text_version", "PLAY-draft-2026-12-15");
        assertThat(consents).allSatisfy(c -> assertThat(c.get("user_id")).isEqualTo(userId));
        assertThat(PLAYER.bodies).hasSize(1);
        assertThat(PLAYER.bodies.get(0))
                .contains("\"userId\":\"" + userId + "\"")
                .contains("\"displayName\":\"Lan\"");
        assertThat(jdbc.sql("SELECT count(*) FROM signup_request WHERE consumed_at IS NULL")
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void theNewAccountSignsInNormally() throws Exception {
        finish(NEW_EMAIL, requestAndGetCode(NEW_EMAIL));

        HttpResponse<String> response = verify(NEW_EMAIL, PASSWORD);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains(jdbc.sql("SELECT id FROM app_user")
                        .query(UUID.class)
                        .single()
                        .toString());
    }

    @Test
    void noAccountExistsBeforeTheCodeIsVerified() throws Exception {
        codeRequest(NEW_EMAIL);

        assertThat(count("app_user")).isZero();
        assertThat(count("consent_record")).isZero();
    }

    @Test
    void everyKindOfBadCodeIsTheSame401() throws Exception {
        List<HttpResponse<String>> refused = new ArrayList<>();
        // wrong code
        String a = requestAndGetCode("a-1@faircourt.local");
        refused.add(finish("a-1@faircourt.local", other(a)));
        // expired
        clock.advance(Duration.ofSeconds(61));
        String b = requestAndGetCode("b-1@faircourt.local");
        clock.advance(Duration.ofMinutes(11));
        refused.add(finish("b-1@faircourt.local", b));
        // used twice
        clock.advance(Duration.ofSeconds(61));
        String c = requestAndGetCode("c-1@faircourt.local");
        assertThat(finish("c-1@faircourt.local", c).statusCode()).isEqualTo(201);
        refused.add(finish("c-1@faircourt.local", c));
        // replaced by a newer request
        clock.advance(Duration.ofSeconds(61));
        String d1 = requestAndGetCode("d-1@faircourt.local");
        clock.advance(Duration.ofSeconds(61));
        codeRequest("d-1@faircourt.local");
        refused.add(finish("d-1@faircourt.local", d1));
        // never requested
        refused.add(finish("nobody@faircourt.local", "12345678"));
        // an email with an account
        insertAccount("member-1@faircourt.local", "old password of the member");
        clock.advance(Duration.ofSeconds(61));
        codeRequest("member-1@faircourt.local");
        refused.add(finish("member-1@faircourt.local", "12345678"));
        List<Long> before = snapshot();
        refused.add(finish("nobody@faircourt.local", "87654321"));

        for (HttpResponse<String> response : refused) {
            assertThat(response.statusCode()).as(response.body()).isEqualTo(401);
            assertThat(response.body()).contains("\"code\":\"UNAUTHENTICATED\"");
            assertThat(sameWithoutRequestId(response.body()))
                    .isEqualTo(sameWithoutRequestId(refused.get(0).body()));
        }
        assertThat(snapshot()).isEqualTo(before);
    }

    @Test
    void aRowWithoutAHashCountsATryLikeAWrongCode() throws Exception {
        insertAccount("member-1@faircourt.local", "old password of the member");
        codeRequest("member-1@faircourt.local");
        String fresh = requestAndGetCode(NEW_EMAIL);

        HttpResponse<String> noHash = finish("member-1@faircourt.local", "12345678");
        HttpResponse<String> wrong = finish(NEW_EMAIL, other(fresh));

        assertThat(noHash.statusCode()).isEqualTo(401);
        assertThat(sameWithoutRequestId(noHash.body())).isEqualTo(sameWithoutRequestId(wrong.body()));
        assertThat(jdbc.sql("SELECT failed_attempts FROM signup_request WHERE code_hash IS NULL")
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT failed_attempts FROM signup_request WHERE code_hash IS NOT NULL")
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void afterFiveWrongTriesEvenTheRightCodeIsDead() throws Exception {
        String code = requestAndGetCode(NEW_EMAIL);
        for (int i = 0; i < 5; i++) {
            assertThat(finish(NEW_EMAIL, other(code)).statusCode()).isEqualTo(401);
        }

        assertThat(jdbc.sql("SELECT failed_attempts FROM signup_request")
                        .query(Integer.class)
                        .single())
                .isEqualTo(5);
        assertThat(jdbc.sql("SELECT consumed_at FROM signup_request")
                        .query(OffsetDateTime.class)
                        .single())
                .isNotNull();
        assertThat(finish(NEW_EMAIL, code).statusCode()).isEqualTo(401);
        assertThat(count("app_user")).isZero();
    }

    @Test
    void parallelWrongGuessesNeverGetMoreThanFiveTries() throws Exception {
        String code = requestAndGetCode(NEW_EMAIL);
        int threads = 24;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return finish(NEW_EMAIL, other(code)).statusCode();
            }));
        }
        start.countDown();
        for (Future<Integer> result : results) {
            assertThat(result.get(120, TimeUnit.SECONDS)).isEqualTo(401);
        }
        pool.shutdown();

        assertThat(jdbc.sql("SELECT failed_attempts FROM signup_request")
                        .query(Integer.class)
                        .single())
                .isEqualTo(5);
        assertThat(jdbc.sql("SELECT consumed_at FROM signup_request")
                        .query(OffsetDateTime.class)
                        .single())
                .isNotNull();
    }

    @Test
    void consentProblemsAre400AndChangeNothing() throws Exception {
        String code = requestAndGetCode(NEW_EMAIL);
        List<Long> before = snapshot();
        String account = "{\"purpose\":\"ACCOUNT\",\"textVersion\":\"ACCOUNT-draft-2026-12-15\"}";
        String play = "{\"purpose\":\"PLAY\",\"textVersion\":\"PLAY-draft-2026-12-15\"}";
        String[] bad = {
            "[" + account + "]",
            "[]",
            "[" + account + "," + play + ",{\"purpose\":\"ADS\",\"textVersion\":\"ADS-1\"}]",
            "[" + account + "," + account + "]",
            "[" + account + "," + account + "," + play + "]"
        };
        for (String consents : bad) {
            HttpResponse<String> response = finish(NEW_EMAIL, code, PASSWORD, "Lan", consents);
            assertThat(response.statusCode()).as(consents).isEqualTo(400);
            assertThat(response.body()).contains("\"code\":\"VALIDATION_FAILED\"");
        }

        assertThat(snapshot()).isEqualTo(before);
        assertThat(finish(NEW_EMAIL, code).statusCode())
                .as("the code still works")
                .isEqualTo(201);
    }

    @Test
    void anOutdatedConsentTextVersionIs409AndChangesNothing() throws Exception {
        String code = requestAndGetCode(NEW_EMAIL);
        List<Long> before = snapshot();
        String old = "[{\"purpose\":\"ACCOUNT\",\"textVersion\":\"ACCOUNT-draft-2000-01-01\"},"
                + "{\"purpose\":\"PLAY\",\"textVersion\":\"PLAY-draft-2026-12-15\"}]";

        HttpResponse<String> response = finish(NEW_EMAIL, code, PASSWORD, "Lan", old);

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("\"code\":\"STATE_CONFLICT\"");
        assertThat(snapshot()).isEqualTo(before);
        assertThat(finish(NEW_EMAIL, code).statusCode()).isEqualTo(201);
    }

    @Test
    void weakPasswordsAre400AndChangeNothing() throws Exception {
        String code = requestAndGetCode(NEW_EMAIL);
        List<Long> before = snapshot();
        String[] bad = {"fourteen chars", "x".repeat(73), NEW_EMAIL, "passwordpassword"};
        for (String password : bad) {
            HttpResponse<String> response = finish(NEW_EMAIL, code, password, "Lan", CONSENTS);
            assertThat(response.statusCode()).as(password).isEqualTo(400);
        }

        assertThat(snapshot()).isEqualTo(before);
        assertThat(finish(NEW_EMAIL, code, "fifteen chars!!", "Lan", CONSENTS).statusCode())
                .isEqualTo(201);
    }

    @Test
    void badDisplayNamesAre400AndChangeNothing() throws Exception {
        String code = requestAndGetCode(NEW_EMAIL);
        List<Long> before = snapshot();
        String[] bad = {"", "   ", "x".repeat(81), "Lan\\u0007"};
        for (String name : bad) {
            HttpResponse<String> response = finish(NEW_EMAIL, code, PASSWORD, name, CONSENTS);
            assertThat(response.statusCode()).as(name).isEqualTo(400);
        }

        assertThat(snapshot()).isEqualTo(before);
        assertThat(PLAYER.bodies).isEmpty();
    }

    @Test
    void twoParallelFinishesWithTheSameCodeMakeOneAccount() throws Exception {
        String code = requestAndGetCode(NEW_EMAIL);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return finish(NEW_EMAIL, code).statusCode();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> result : results) {
            statuses.add(result.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(statuses).containsExactlyInAnyOrder(201, 401);
        assertThat(count("app_user")).isEqualTo(1);
        assertThat(count("consent_record")).isEqualTo(2);
        UUID userId = jdbc.sql("SELECT id FROM app_user").query(UUID.class).single();
        assertThat(PLAYER.bodies).isNotEmpty().allSatisfy(b -> assertThat(b).contains(userId.toString()));
    }

    @Test
    void whenPlayerServiceFailsNothingIsWrittenAndTheSameCodeWorksLater() throws Exception {
        String code = requestAndGetCode(NEW_EMAIL);
        PLAYER.down();

        HttpResponse<String> down = finish(NEW_EMAIL, code);

        assertThat(down.statusCode()).isEqualTo(503);
        assertThat(down.body()).contains("\"code\":\"SERVICE_UNAVAILABLE\"");
        assertThat(count("app_user")).isZero();
        assertThat(count("consent_record")).isZero();
        UUID planned = jdbc.sql("SELECT planned_user_id FROM signup_request WHERE consumed_at IS NULL")
                .query(UUID.class)
                .single();

        PLAYER.up();
        PLAYER.failStatus = 500;
        HttpResponse<String> broken = finish(NEW_EMAIL, code);

        assertThat(broken.statusCode()).isEqualTo(503);
        assertThat(count("app_user")).isZero();

        PLAYER.failStatus = 0;
        HttpResponse<String> ok = finish(NEW_EMAIL, code);

        assertThat(ok.statusCode()).isEqualTo(201);
        assertThat(jdbc.sql("SELECT id FROM app_user").query(UUID.class).single())
                .isEqualTo(planned);
    }

    @Test
    void aCodeThatExpiresDuringTheProfileCallGivesNoAccountAndOneOrphanLine(CapturedOutput output) throws Exception {
        String code = requestAndGetCode(NEW_EMAIL);
        PLAYER.onMembers = () -> clock.advance(Duration.ofMinutes(11));

        HttpResponse<String> response = finish(NEW_EMAIL, code);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(count("app_user")).isZero();
        UUID planned = jdbc.sql("SELECT planned_user_id FROM signup_request")
                .query(UUID.class)
                .single();
        assertThat(occurrences(output.getAll(), "signup.orphan_profile userId=" + planned))
                .isEqualTo(1);
        assertThat(output.getAll()).doesNotContain(NEW_EMAIL, "Lan");
    }

    @Test
    void anEmailTakenDuringTheProfileCallGivesNoSecondAccountAndOneOrphanLine(CapturedOutput output) throws Exception {
        String code = requestAndGetCode(NEW_EMAIL);
        PLAYER.onMembers = () -> jdbc.sql("INSERT INTO app_user (id, email, password_hash) VALUES (:id, :e, 'taken')")
                .param("id", UUID.randomUUID())
                .param("e", NEW_EMAIL)
                .update();

        HttpResponse<String> response = finish(NEW_EMAIL, code);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(count("app_user")).isEqualTo(1);
        assertThat(jdbc.sql("SELECT password_hash FROM app_user")
                        .query(String.class)
                        .single())
                .isEqualTo("taken");
        assertThat(count("consent_record")).isZero();
        assertThat(occurrences(output.getAll(), "signup.orphan_profile")).isEqualTo(1);
    }

    private static int occurrences(String text, String part) {
        int count = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + part.length())) {
            count++;
        }
        return count;
    }

    @Test
    void signupNeverTouchesAnExistingAccount() throws Exception {
        insertAccount("member-1@faircourt.local", "old password of the member");
        Map<String, Object> before = jdbc.sql("SELECT password_hash, password_changed_at FROM app_user")
                .query()
                .singleRow();

        HttpResponse<String> asked = codeRequest("member-1@faircourt.local");
        HttpResponse<String> finished = finish("member-1@faircourt.local", "12345678");

        assertThat(asked.statusCode()).isEqualTo(202);
        assertThat(finished.statusCode()).isEqualTo(401);
        assertThat(jdbc.sql("SELECT password_hash, password_changed_at FROM app_user")
                        .query()
                        .singleRow())
                .isEqualTo(before);
        assertThat(count("consent_record")).isZero();
        assertThat(verify("member-1@faircourt.local", "old password of the member")
                        .statusCode())
                .isEqualTo(200);
    }

    @Test
    void neitherCodesNorPasswordsNorEmailsNorNamesAreEverLogged(CapturedOutput output) throws Exception {
        insertAccount("member-1@faircourt.local", "old password of the member");
        String code = requestAndGetCode(NEW_EMAIL);
        codeRequest("member-1@faircourt.local");
        finish(NEW_EMAIL, other(code));
        finish(NEW_EMAIL, code);
        mail.failing = true;
        clock.advance(Duration.ofSeconds(61));
        codeRequest("again-1@faircourt.local");
        String storedCodeHash = jdbc.sql("SELECT code_hash FROM signup_request WHERE code_hash IS NOT NULL LIMIT 1")
                .query(String.class)
                .single();

        assertThat(output.getAll())
                .doesNotContain(
                        code, PASSWORD, NEW_EMAIL, "member-1@faircourt.local", "again-1@faircourt.local", "Lan\"")
                .doesNotContain("$2a$");
        assertThat(storedCodeHash).doesNotContain(code);
        assertThat(jdbc.sql("SELECT count(*) FROM signup_request WHERE email_hash LIKE '%@%'")
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void consentRecordsHoldNoIpAddressAndNoUserAgent() {
        assertThat(jdbc.sql("""
						SELECT column_name FROM information_schema.columns
						WHERE table_schema = 'auth' AND table_name = 'consent_record' ORDER BY column_name""").query(String.class).list())
                .containsExactly("accepted_at", "id", "purpose", "text_version", "user_id");
    }
}
