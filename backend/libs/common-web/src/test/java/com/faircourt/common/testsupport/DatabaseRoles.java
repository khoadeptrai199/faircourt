package com.faircourt.common.testsupport;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Helpers for the per-service database role tests (Security baseline, plan TC-18 and TC-19). The roles themselves are
 * created by postgres/init/02-service-roles.sh (or scripts/db-roles.sh) in faircourt_test; tests only use them.
 */
public final class DatabaseRoles {

    private DatabaseRoles() {}

    /** Connection as the given role, for checks that must not run as the service's own datasource user. */
    public static DriverManagerDataSource dataSource(String url, String user, String password) {
        return new DriverManagerDataSource(url, user, password);
    }

    public static JdbcClient client(String url, String user, String password) {
        return JdbcClient.create(dataSource(url, user, password));
    }

    /**
     * Checks that another service's schema exists. The schemas are created by postgres/init/02-service-roles.sh
     * (migration roles may not create schemas), so a missing one means the role script was not run. Without the
     * check, the refusal under test could be mistaken for "schema does not exist".
     */
    public static void ensureSchemaExists(String url, String service) {
        String migrateRole = "fc_" + service + "_migrate";
        String variable = "FC_" + service.toUpperCase() + "_MIGRATE_PASSWORD";
        String password = System.getenv(variable);
        if (password == null || password.isBlank()) {
            throw new IllegalStateException(variable + " must be set so the test can check the schema " + service);
        }
        boolean exists = client(url, migrateRole, password)
                .sql("SELECT EXISTS (SELECT 1 FROM pg_namespace WHERE nspname = :name)")
                .param("name", service)
                .query(Boolean.class)
                .single();
        if (!exists) {
            throw new IllegalStateException("Schema " + service + " is missing: run ./scripts/db-roles.sh");
        }
    }

    /** Runs one statement as the given role inside a transaction that is always rolled back. */
    public static void executeAndRollBack(String url, String user, String password, String sql) throws SQLException {
        try (Connection connection = dataSource(url, user, password).getConnection()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.execute(sql);
            } finally {
                connection.rollback();
            }
        }
    }
}
