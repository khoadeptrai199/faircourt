package com.faircourt.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.faircourt.auth.seed.LocalDemoSeeder;
import com.faircourt.common.testsupport.IntegrationTest;
import com.faircourt.common.testsupport.TestDatabase;
import java.io.IOException;
import java.util.Arrays;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/**
 * The "staging" profile (Staging deployment, decision D-5; plan TC-14, TC-15): the demo seed runs with fake data, but
 * the demo password comes only from DEMO_PASSWORD (a secret file on the server) and has no default.
 */
class StagingSeedProfileIT {

    private static final String LOCAL_DEMO_PASSWORD = "FairCourtDemo!1";

    /** TC-14: with the staging profile and a demo password given, the seed uses that password. */
    @Nested
    @IntegrationTest
    @ActiveProfiles("staging")
    @TestPropertySource(properties = "DEMO_PASSWORD=staging-test-only-password")
    class WithADemoPassword {

        @Autowired
        LocalDemoSeeder seeder;

        @Autowired
        Flyway flyway;

        @Autowired
        JdbcClient jdbc;

        @Autowired
        PasswordEncoder passwordEncoder;

        @BeforeEach
        void resetTestSchema() {
            TestDatabase.reset(jdbc, flyway);
        }

        @Test
        void theStagingSeedCreatesTheDemoAccountsWithTheGivenPasswordAndNotTheLocalOne() {
            boolean created = seeder.seed();

            assertThat(created).isTrue();
            assertThat(jdbc.sql("SELECT count(*) FROM app_user")
                            .query(Long.class)
                            .single())
                    .isEqualTo(9);
            String hostHash = jdbc.sql("SELECT password_hash FROM app_user WHERE email = 'host@faircourt.local'")
                    .query(String.class)
                    .single();
            assertThat(passwordEncoder.matches("staging-test-only-password", hostHash))
                    .isTrue();
            assertThat(passwordEncoder.matches(LOCAL_DEMO_PASSWORD, hostHash)).isFalse();
        }
    }

    /**
     * TC-15, configuration part: with only the staging file and no DEMO_PASSWORD, the demo password cannot be resolved,
     * so it has no default. Checked on the file alone because the test container itself has a DEMO_PASSWORD in its
     * environment (for the end-to-end smoke test). That the service really refuses to start without it is checked by
     * starting the staging Compose stack without the secret file (implement.md, TC-15).
     */
    @Test
    void theStagingFileGivesTheDemoPasswordNoDefault() throws IOException {
        MutablePropertySources sources = new MutablePropertySources();
        new YamlPropertySourceLoader()
                .load("staging", new ClassPathResource("application-staging.yaml"))
                .forEach(sources::addLast);
        PropertySourcesPropertyResolver resolver = new PropertySourcesPropertyResolver(sources);

        assertThatThrownBy(() -> resolver.getRequiredProperty("faircourt.seed.password"))
                .hasMessageContaining("DEMO_PASSWORD");
        assertThat(resolver.getRequiredProperty("faircourt.seed.host-email")).isEqualTo("host@faircourt.local");
    }

    /** TC-15, code part: the seeder runs under the staging profile and its password has no default of its own. */
    @Test
    void theSeederRunsUnderTheStagingProfileAndTakesThePasswordWithoutADefault() {
        assertThat(LocalDemoSeeder.class.getAnnotation(Profile.class).value()).contains("staging");
        String[] valueExpressions = Arrays.stream(LocalDemoSeeder.class.getConstructors()[0].getParameters())
                .filter(parameter -> parameter.isAnnotationPresent(Value.class))
                .map(parameter -> parameter.getAnnotation(Value.class).value())
                .toArray(String[]::new);
        assertThat(valueExpressions).contains("${faircourt.seed.password}");
    }
}
