package com.faircourt.playmatch.game;

import com.faircourt.common.identity.CallerIdentity;
import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.playmatch.access.AccessPolicy;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The host turns "Show in Discovery" on or off for one game (Game list design 3.4). One local transaction: the game row
 * is locked {@code FOR UPDATE}, the state and venue (from the list and active) are checked, then the flag is written.
 */
@Service
public class GameListingService {

    private final JdbcClient jdbc;
    private final AccessPolicy policy;

    public GameListingService(JdbcClient jdbc, AccessPolicy policy) {
        this.jdbc = jdbc;
        this.policy = policy;
    }

    @Transactional
    public HostListingResponse setListed(CallerIdentity caller, UUID gameId, boolean listed) {
        policy.requireHost(caller, gameId);
        Row row = jdbc.sql("""
                SELECT g.state, g.venue_id, v.active AS venue_active
                FROM game g LEFT JOIN venue v ON v.id = g.venue_id
                WHERE g.id = :gameId FOR UPDATE OF g""")
                .param("gameId", gameId)
                .query((rs, rowNum) -> new Row(
                        GameState.valueOf(rs.getString("state")),
                        rs.getObject("venue_id", UUID.class) != null && rs.getBoolean("venue_active")))
                .optional()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        if (row.state() != GameState.OPEN) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "This game is closed.");
        }
        if (listed && !row.hasActiveVenue()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        jdbc.sql("UPDATE game SET listed = :listed WHERE id = :gameId")
                .param("listed", listed)
                .param("gameId", gameId)
                .update();
        return new HostListingResponse(listed);
    }

    private record Row(GameState state, boolean hasActiveVenue) {}
}
