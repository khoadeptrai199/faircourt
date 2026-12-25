package com.faircourt.playmatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.faircourt.common.testsupport.IntegrationTest;
import com.faircourt.common.testsupport.TestDatabase;
import com.faircourt.playmatch.game.GameVisibility;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Migration V4 (Game visibility plan, TC-27 and TC-28): the schema is brought to V3, V3-shaped rows are inserted, then
 * Flyway migrates to the latest version. Runs against the dedicated faircourt_test database like the other ITs.
 */
@IntegrationTest
class GameVisibilityMigrationIT {

    @Autowired
    Flyway flyway;

    @Autowired
    JdbcClient jdbc;

    private UUID venue;

    @BeforeEach
    void resetToV3() {
        TestDatabase.reset(jdbc, flyway);
        flyway.clean();
        Flyway.configure()
                .configuration(flyway.getConfiguration())
                .target("3")
                .load()
                .migrate();
        venue = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO venue (id, name, address, area, latitude, longitude)
                VALUES (:id, 'Venue One', '1 Test Street', 'District 1', 10.776, 106.700)""").param("id", venue).update();
    }

    private void insertV3Game(String code, boolean listed, boolean withVenue, String state) {
        jdbc.sql("""
                INSERT INTO game (id, public_code, host_user_id, title, venue, starts_at, ends_at, court_count, state,
                                  venue_id, listed)
                VALUES (:id, :code, :host, 'Game ' || :code, 'Venue One', :startsAt, :endsAt, 2, :state, :venue,
                        :listed)""")
                .param("id", UUID.randomUUID())
                .param("code", code)
                .param("host", UUID.randomUUID())
                .param("startsAt", OffsetDateTime.of(2026, 12, 24, 11, 0, 0, 0, ZoneOffset.UTC))
                .param("endsAt", OffsetDateTime.of(2026, 12, 24, 14, 0, 0, 0, ZoneOffset.UTC))
                .param("state", state)
                .param("venue", withVenue ? venue : null)
                .param("listed", listed)
                .update();
    }

    private Map<String, Object> rowWithoutVisibility(String code) {
        Map<String, Object> row = jdbc.sql("SELECT * FROM game WHERE public_code = :code")
                .param("code", code)
                .query()
                .singleRow();
        row.remove("visibility");
        row.remove("listed");
        return row;
    }

    private String visibilityOf(String code) {
        return jdbc.sql("SELECT visibility FROM game WHERE public_code = :code")
                .param("code", code)
                .query(String.class)
                .single();
    }

    /** TC-27: listed games become SIGNED_IN, every other game LINK_ONLY; nothing else changes. */
    @Test
    void migratingFromV3CopiesListedToSignedInAndEverythingElseToLinkOnly() {
        insertV3Game("AAAAAAAA", true, true, "OPEN");
        insertV3Game("BBBBBBBB", false, true, "OPEN");
        insertV3Game("CCCCCCCC", false, false, "OPEN");
        insertV3Game("DDDDDDDD", true, true, "CLOSED");
        List<String> codes = List.of("AAAAAAAA", "BBBBBBBB", "CCCCCCCC", "DDDDDDDD");
        Map<String, Map<String, Object>> before = new java.util.HashMap<>();
        for (String code : codes) {
            Map<String, Object> row = jdbc.sql("SELECT * FROM game WHERE public_code = :code")
                    .param("code", code)
                    .query()
                    .singleRow();
            row.remove("listed");
            before.put(code, row);
        }

        flyway.migrate();

        assertThat(visibilityOf("AAAAAAAA")).isEqualTo("SIGNED_IN");
        assertThat(visibilityOf("BBBBBBBB")).isEqualTo("LINK_ONLY");
        assertThat(visibilityOf("CCCCCCCC")).isEqualTo("LINK_ONLY");
        assertThat(visibilityOf("DDDDDDDD")).isEqualTo("SIGNED_IN");
        for (String code : codes) {
            assertThat(rowWithoutVisibility(code)).as(code).isEqualTo(before.get(code));
        }
        assertThat(jdbc.sql("SELECT count(*) FROM game").query(Long.class).single())
                .isEqualTo(4);
        assertThat(jdbc.sql("SELECT max(version::int) FROM flyway_schema_history WHERE success")
                        .query(Integer.class)
                        .single())
                .isEqualTo(4);
    }

    /** TC-28: the shape after V4. */
    @Test
    void afterV4TheListedColumnAndIndexAreGoneAndTheVisibilityConstraintsHold() {
        flyway.migrate();

        assertThat(jdbc.sql("""
                        SELECT count(*) FROM information_schema.columns
                        WHERE table_schema = current_schema() AND table_name = 'game' AND column_name = 'listed'""").query(Long.class).single()).isZero();
        List<String> indexes = jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = current_schema()")
                .query(String.class)
                .list();
        assertThat(indexes).contains("ix_game_visible").doesNotContain("ix_game_listed");
        assertThat(jdbc.sql("""
                        SELECT indexdef FROM pg_indexes
                        WHERE schemaname = current_schema() AND indexname = 'ix_game_visible'""").query(String.class).single()).contains("visibility");
        List<String> constraints = jdbc.sql("""
                        SELECT conname FROM pg_constraint
                        WHERE conrelid = 'game'::regclass""").query(String.class).list();
        assertThat(constraints)
                .contains("ck_game_visibility", "ck_game_visible_needs_venue")
                .doesNotContain("ck_game_listed_needs_venue");

        insertRow("DEFAULT1", null, null);
        assertThat(visibilityOf("DEFAULT1")).isEqualTo("LINK_ONLY");
        assertThatThrownBy(() -> insertRow("NOVENUE1", "EVERYONE", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertRow("BADLEVEL", "PUBLIC", venue))
                .isInstanceOf(DataIntegrityViolationException.class);
        for (GameVisibility level : GameVisibility.values()) {
            insertRow("LEVEL" + level.ordinal() + "00", level.name(), venue);
            assertThat(visibilityOf("LEVEL" + level.ordinal() + "00")).isEqualTo(level.name());
        }
    }

    /** A null visibility leaves the column out of the INSERT, so the column DEFAULT is what is stored. */
    private void insertRow(String code, String visibility, UUID venueId) {
        String column = visibility == null ? "" : ", visibility";
        String value = visibility == null ? "" : ", :visibility";
        var statement = jdbc.sql("INSERT INTO game (id, public_code, host_user_id, title, venue, starts_at, ends_at, "
                        + "court_count, venue_id" + column + ") VALUES (:id, :code, :host, 'Row', 'Venue One', "
                        + ":startsAt, :endsAt, 2, :venue" + value + ")")
                .param("id", UUID.randomUUID())
                .param("code", code)
                .param("host", UUID.randomUUID())
                .param("startsAt", OffsetDateTime.of(2026, 12, 24, 11, 0, 0, 0, ZoneOffset.UTC))
                .param("endsAt", OffsetDateTime.of(2026, 12, 24, 14, 0, 0, 0, ZoneOffset.UTC))
                .param("venue", venueId);
        if (visibility != null) {
            statement = statement.param("visibility", visibility);
        }
        statement.update();
    }
}
