package com.faircourt.playmatch.match;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.playmatch.guest.PlayerClient;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * The participant check for rating-service (Match-fit feedback design section 3.3). A guest is found by attendance
 * id; a member by account id, which is first turned into the player profile id through player-service (503 when it
 * does not answer). Anyone who is not a participant of that match of that game is 404.
 */
@Service
public class MatchParticipantService {

    private final MatchParticipantQuery query;
    private final PlayerClient playerClient;

    public MatchParticipantService(MatchParticipantQuery query, PlayerClient playerClient) {
        this.query = query;
        this.playerClient = playerClient;
    }

    public MatchParticipantResponse byAttendance(UUID gameId, UUID matchId, UUID attendanceId) {
        return query.byAttendance(gameId, matchId, attendanceId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    public MatchParticipantResponse byUser(UUID gameId, UUID matchId, UUID userId) {
        return playerClient
                .findMember(userId)
                .flatMap(playerId -> query.byPlayer(gameId, matchId, playerId))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }
}
