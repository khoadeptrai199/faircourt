package com.faircourt.rating;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.faircourt.common.testsupport.IntegrationTest;
import com.faircourt.common.testsupport.TestDatabase;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * PostgreSQL-backed checks for the rating schema (design section 4; plan TC-15). Runs against the dedicated
 * faircourt_test database; Flyway cleans only the "rating" schema.
 */
@IntegrationTest
class RatingSchemaIT {

    @Autowired
    Flyway flyway;

    @Autowired
    JdbcClient jdbc;

    @BeforeEach
    void resetTestSchema() {
        TestDatabase.reset(jdbc, flyway);
    }

    private void insert(UUID match, UUID attendance, String fit) {
        jdbc.sql("INSERT INTO match_feedback (match_id, attendance_id, fit) VALUES (:m, :a, :f)")
                .param("m", match)
                .param("a", attendance)
                .param("f", fit)
                .update();
    }

    @Test
    void migrationCreatesOnlyTheFeedbackTableInTheRatingSchema() {
        assertThat(jdbc.sql("SELECT current_schema()").query(String.class).single())
                .isEqualTo("rating");
        assertThat(jdbc.sql("""
						SELECT table_name FROM information_schema.tables
						WHERE table_schema = 'rating' ORDER BY table_name""").query(String.class).list()).containsExactly("flyway_schema_history", "match_feedback");
    }

    @Test
    void primaryKeyIsMatchAndAttendanceAndThereIsNoForeignKey() {
        assertThat(jdbc.sql("""
						SELECT kcu.column_name
						FROM information_schema.table_constraints tc
						JOIN information_schema.key_column_usage kcu
						  ON kcu.constraint_name = tc.constraint_name AND kcu.table_schema = tc.table_schema
						WHERE tc.table_schema = 'rating' AND tc.table_name = 'match_feedback'
						  AND tc.constraint_type = 'PRIMARY KEY'
						ORDER BY kcu.ordinal_position""").query(String.class).list()).containsExactly("match_id", "attendance_id");
        assertThat(jdbc.sql("""
						SELECT count(*) FROM information_schema.table_constraints
						WHERE table_schema = 'rating' AND constraint_type = 'FOREIGN KEY'""").query(Long.class).single()).isZero();
    }

    @Test
    void theCheckAcceptsTheThreeFitsIncludingTheElevenCharacterOneAndRejectsOthers() {
        UUID match = UUID.randomUUID();

        insert(match, UUID.randomUUID(), "TOO_EASY");
        insert(match, UUID.randomUUID(), "ABOUT_RIGHT");
        insert(match, UUID.randomUUID(), "TOO_HARD");

        assertThat(jdbc.sql("SELECT count(*) FROM match_feedback")
                        .query(Long.class)
                        .single())
                .isEqualTo(3);
        assertThatThrownBy(() -> insert(match, UUID.randomUUID(), "GOOD"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.sql("SELECT count(*) FROM match_feedback")
                        .query(Long.class)
                        .single())
                .isEqualTo(3);
    }

    @Test
    void theSameMatchAndAttendanceCannotBeStoredTwice() {
        UUID match = UUID.randomUUID();
        UUID attendance = UUID.randomUUID();
        insert(match, attendance, "TOO_EASY");

        assertThatThrownBy(() -> insert(match, attendance, "TOO_HARD"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.sql("SELECT fit FROM match_feedback")
                        .query(String.class)
                        .single())
                .isEqualTo("TOO_EASY");
    }

    @Test
    void flywayHistoryLivesInTheRatingSchema() {
        assertThat(jdbc.sql("""
						SELECT count(*) FROM rating.flyway_schema_history WHERE version = '1' AND success""").query(Long.class).single()).isEqualTo(1);
    }
}
