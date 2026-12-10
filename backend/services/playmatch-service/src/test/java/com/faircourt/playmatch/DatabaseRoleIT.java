package com.faircourt.playmatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.faircourt.common.testsupport.DatabaseRoles;
import com.faircourt.common.testsupport.IntegrationTest;
import com.faircourt.common.testsupport.TestDatabase;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Database roles of the playmatch service (Security baseline, OD-39; plan TC-18 and TC-19). The datasource of this test is the
 * service's application role; Flyway runs as its migration role. Runs against faircourt_test with the roles that
 * postgres/init/02-service-roles.sh creates.
 */
@IntegrationTest
class DatabaseRoleIT {

    private static final String OWN_TABLE = "game";
    private static final List<String> OTHER_SERVICES = List.of("auth", "player", "rating");

    @Autowired
    Flyway flyway;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    Environment environment;

    @BeforeEach
    void resetTestSchema() {
        TestDatabase.reset(jdbc, flyway);
    }

    private String url() {
        return environment.getRequiredProperty("spring.datasource.url");
    }

    private String migrateRole() {
        return environment.getRequiredProperty("spring.flyway.user");
    }

    private String migratePassword() {
        return environment.getRequiredProperty("spring.flyway.password");
    }

    @Test
    void theDatasourceConnectsAsTheApplicationRoleOfThisService() {
        assertThat(jdbc.sql("SELECT current_user").query(String.class).single()).isEqualTo("fc_playmatch_app");
        assertThat(migrateRole()).isEqualTo("fc_playmatch_migrate");
    }

    @Test
    void theApplicationRoleReadsAndWritesItsOwnSchema() {
        assertThatCode(() -> {
                    jdbc.sql("SELECT count(*) FROM " + OWN_TABLE)
                            .query(Long.class)
                            .single();
                    jdbc.sql("DELETE FROM " + OWN_TABLE).update();
                })
                .doesNotThrowAnyException();
    }

    @Test
    void theApplicationRoleIsRefusedOnEveryOtherServiceSchema() {
        for (String other : OTHER_SERVICES) {
            DatabaseRoles.ensureSchemaExists(url(), other);
        }

        for (String other : OTHER_SERVICES) {
            assertThatThrownBy(() -> jdbc.sql("SELECT 1 FROM " + other + ".flyway_schema_history")
                            .query(Integer.class)
                            .list())
                    .as("read of schema %s", other)
                    .rootCause()
                    .hasMessageContaining("permission denied");
        }
    }

    @Test
    void theApplicationRoleCannotCreateATableInItsOwnSchema() {
        assertThatThrownBy(
                        () -> jdbc.sql("CREATE TABLE role_probe (id integer)").update())
                .rootCause()
                .hasMessageContaining("permission denied");
    }

    @Test
    void theMigrationRoleCanCreateATableInTheSchemaItOwns() {
        assertThatCode(() -> DatabaseRoles.executeAndRollBack(
                        url(), migrateRole(), migratePassword(), "CREATE TABLE playmatch.role_probe (id integer)"))
                .doesNotThrowAnyException();
    }
}
