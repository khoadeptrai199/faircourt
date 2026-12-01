package com.faircourt.playmatch.match;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Read projection for the participant check (Match-fit feedback; AD-02): does this caller have an attendance row in
 * this game and a {@code match_player} row in this match of this game, and what state is the match in. A row of
 * another game, another match or another person is simply not found. Only the caller's attendance id and the match
 * state are selected.
 */
@Component
public class MatchParticipantQuery {

    private static final String SELECT = """
            SELECT a.id AS attendance_id, m.state AS match_state
            FROM attendance a
            JOIN match_player mp ON mp.attendance_id = a.id AND mp.game_id = a.game_id
            JOIN play_match m ON m.id = mp.match_id AND m.game_id = a.game_id
            WHERE a.game_id = :game AND m.id = :match
            """;

    private final JdbcClient jdbc;

    public MatchParticipantQuery(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** A guest's own row: the attendance id came from a valid guest cookie. */
    public Optional<MatchParticipantResponse> byAttendance(UUID gameId, UUID matchId, UUID attendanceId) {
        return jdbc.sql(SELECT + "AND a.id = :attendance")
                .param("game", gameId)
                .param("match", matchId)
                .param("attendance", attendanceId)
                .query(MatchParticipantQuery::row)
                .optional();
    }

    /** A member's own row: the player id is the profile of the signed-in account. */
    public Optional<MatchParticipantResponse> byPlayer(UUID gameId, UUID matchId, UUID playerId) {
        return jdbc.sql(SELECT + "AND a.player_id = :player")
                .param("game", gameId)
                .param("match", matchId)
                .param("player", playerId)
                .query(MatchParticipantQuery::row)
                .optional();
    }

    private static MatchParticipantResponse row(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new MatchParticipantResponse(
                rs.getObject("attendance_id", UUID.class), MatchState.valueOf(rs.getString("match_state")));
    }
}
