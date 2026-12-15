package com.faircourt.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.testsupport.TestDatabase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** TC-25: with the signup switch off both routes answer 404 before any work (Public signup design 5.4). */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.flyway.clean-disabled=false", "faircourt.signup.enabled=false"})
@Import(TestMailConfig.class)
class SignupDisabledIT {

    private static final SignupPlayerStub PLAYER = new SignupPlayerStub();

    @DynamicPropertySource
    static void playerServiceIsTheStub(DynamicPropertyRegistry registry) {
        registry.add("faircourt.services.player-url", PLAYER::url);
    }

    @Autowired
    Flyway flyway;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    TestMailConfig.RecordingMailSender mail;

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void reset() {
        TestDatabase.reset(jdbc, flyway);
        mail.clear();
        PLAYER.reset();
    }

    private HttpResponse<String> post(String path, String json) throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void bothRoutesAre404ForNewAndExistingEmailsWithNoRowNoMailAndNoProfileCall() throws Exception {
        jdbc.sql("INSERT INTO app_user (id, email, password_hash) VALUES (:id, 'member-1@faircourt.local', :hash)")
                .param("id", UUID.randomUUID())
                .param("hash", passwordEncoder.encode("old password of the member"))
                .update();
        String consents = "[{\"purpose\":\"ACCOUNT\",\"textVersion\":\"ACCOUNT-draft-2026-12-15\"},"
                + "{\"purpose\":\"PLAY\",\"textVersion\":\"PLAY-draft-2026-12-15\"}]";

        for (String email : new String[] {"new-1@faircourt.local", "member-1@faircourt.local"}) {
            HttpResponse<String> code = post("/api/v1/auth/signup/code", "{\"email\":\"" + email + "\"}");
            HttpResponse<String> finish = post(
                    "/api/v1/auth/signup",
                    "{\"email\":\"" + email
                            + "\",\"code\":\"12345678\",\"password\":\"a brand new passphrase\","
                            + "\"displayName\":\"Lan\",\"consents\":" + consents + "}");

            assertThat(code.statusCode()).as(email).isEqualTo(404);
            assertThat(finish.statusCode()).as(email).isEqualTo(404);
            assertThat(code.body()).contains("\"code\":\"NOT_FOUND\"");
        }
        assertThat(jdbc.sql("SELECT count(*) FROM signup_request")
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(mail.sent).isEmpty();
        assertThat(PLAYER.bodies).isEmpty();
    }

    @Test
    void malformedAndWrongTypeBodiesAre404TooBecauseTheSwitchComesBeforeValidation() throws Exception {
        for (String path : new String[] {"/api/v1/auth/signup/code", "/api/v1/auth/signup"}) {
            assertThat(post(path, "{not json").statusCode()).as(path).isEqualTo(404);
            assertThat(post(path, "{\"email\":\"no-at-sign\"}").statusCode())
                    .as(path)
                    .isEqualTo(404);
            assertThat(post(path, "{}").statusCode()).as(path).isEqualTo(404);
            HttpResponse<String> wrongType = http.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                            .header("Content-Type", "text/plain")
                            .POST(HttpRequest.BodyPublishers.ofString("hello"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(wrongType.statusCode()).as(path + " text/plain").isEqualTo(404);
            assertThat(wrongType.body()).contains("\"code\":\"NOT_FOUND\"").contains("requestId");
        }
        assertThat(PLAYER.bodies).isEmpty();
    }
}
