package com.faircourt.playmatch.attendance;

import com.faircourt.playmatch.match.MatchState;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Read projection for "my game" (AD-02): selects only the {@code state} of one row and, through the caller's own
 * unreleased {@code match_player} row, that match's number, court and state; and only if the row belongs to the given
 * game. One statement, so state and assignment come from the same snapshot. The caller's identity (a player id or an
 * attendance id) was resolved by the gateway; a row of another game or another person is simply not found. No other
 * {@code match_player} row, team, name or band is read.
 */
@Component
public class MyAttendanceQuery {

    /** The caller's state and optional own assignment. */
    public record MyAttendanceRow(
            UUID attendanceId, AttendanceState state, MyAssignment assignment, LastFinishedMatch lastFinishedMatch) {}

    private static final String SELECT = """
            SELECT a.id AS attendance_id, a.state, m.match_no, m.court_no, m.state AS match_state,
                   lf.match_id AS last_match_id, lf.match_no AS last_match_no, lf.court_no AS last_court_no,
                   lf.state AS last_match_state
            FROM attendance a
            LEFT JOIN match_player mp
                   ON mp.attendance_id = a.id AND mp.game_id = a.game_id AND mp.released_at IS NULL
            LEFT JOIN play_match m ON m.id = mp.match_id AND m.game_id = a.game_id
            LEFT JOIN LATERAL (
                SELECT lm.id AS match_id, lm.match_no, lm.court_no, lm.state
                FROM match_player lmp
                JOIN play_match lm ON lm.id = lmp.match_id AND lm.game_id = a.game_id
                WHERE lmp.attendance_id = a.id AND lmp.game_id = a.game_id AND lmp.released_at IS NOT NULL
                ORDER BY lmp.released_at DESC, lm.match_no DESC
                LIMIT 1
            ) lf ON TRUE
            """;

    private final JdbcClient jdbc;

    public MyAttendanceQuery(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** A guest's own row: the attendance id came from a valid guest cookie. */
    public Optional<MyAttendanceRow> byAttendance(UUID gameId, UUID attendanceId) {
        return jdbc.sql(SELECT + "WHERE a.id = :attendance AND a.game_id = :game")
                .param("attendance", attendanceId)
                .param("game", gameId)
                .query(MyAttendanceQuery::row)
                .optional();
    }

    /** A member's own row: the player id is the profile of the signed-in account. */
    public Optional<MyAttendanceRow> byPlayer(UUID gameId, UUID playerId) {
        return jdbc.sql(SELECT + "WHERE a.player_id = :player AND a.game_id = :game")
                .param("player", playerId)
                .param("game", gameId)
                .query(MyAttendanceQuery::row)
                .optional();
    }

    private static MyAttendanceRow row(ResultSet rs, int rowNum) throws SQLException {
        AttendanceState state = AttendanceState.valueOf(rs.getString("state"));
        String matchState = rs.getString("match_state");
        MyAssignment assignment = matchState == null
                ? null
                : new MyAssignment(rs.getInt("match_no"), rs.getInt("court_no"), MatchState.valueOf(matchState));
        // Offered only when the caller has no unreleased match and the latest released one ended FINISHED.
        LastFinishedMatch last = assignment == null && lastState(rs) == MatchState.FINISHED
                ? new LastFinishedMatch(
                        rs.getObject("last_match_id", UUID.class),
                        rs.getInt("last_match_no"),
                        rs.getInt("last_court_no"))
                : null;
        return new MyAttendanceRow(rs.getObject("attendance_id", UUID.class), state, assignment, last);
    }

    /** State of the latest released match, or {@code null} when the caller has none. */
    private static MatchState lastState(ResultSet rs) throws SQLException {
        String value = rs.getString("last_match_state");
        return value == null ? null : MatchState.valueOf(value);
    }
}
