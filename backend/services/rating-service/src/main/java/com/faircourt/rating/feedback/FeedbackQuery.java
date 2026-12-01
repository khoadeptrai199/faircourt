package com.faircourt.rating.feedback;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Read projection for "has this player already answered this match?" (Match-fit feedback design section 3.3). Reads
 * only the rating schema; returns a yes/no, never the answer itself.
 */
@Component
public class FeedbackQuery {

    private final JdbcClient jdbc;

    public FeedbackQuery(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean answered(UUID matchId, UUID attendanceId) {
        return jdbc.sql("""
						SELECT EXISTS (SELECT 1 FROM match_feedback
						               WHERE match_id = :match AND attendance_id = :attendance)""")
                .param("match", matchId)
                .param("attendance", attendanceId)
                .query(Boolean.class)
                .single();
    }
}
