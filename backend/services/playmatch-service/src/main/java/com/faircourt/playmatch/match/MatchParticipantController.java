package com.faircourt.playmatch.match;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal route called only by rating-service (AD-15; Match-fit feedback design section 3.3): {@code GET
 * /internal/v1/games/{gameId}/matches/{matchId}/participant?userId=|attendanceId=} (exactly one). Answers the caller's
 * own attendance id and the match state, or 404 with no hint whether the game, the match or the person is unknown. The
 * ids name the caller the gateway resolved, not a claim of the browser.
 */
@RestController
public class MatchParticipantController {

    private final MatchParticipantService service;

    public MatchParticipantController(MatchParticipantService service) {
        this.service = service;
    }

    @GetMapping("/internal/v1/games/{gameId}/matches/{matchId}/participant")
    public ResponseEntity<MatchParticipantResponse> participant(
            @PathVariable String gameId,
            @PathVariable String matchId,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String attendanceId) {
        if ((userId == null) == (attendanceId == null)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        UUID game = pathId(gameId);
        UUID match = pathId(matchId);
        MatchParticipantResponse answer = attendanceId != null
                ? service.byAttendance(game, match, uuidParam(attendanceId))
                : service.byUser(game, match, uuidParam(userId));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    /** An unknown or malformed game or match id is 404, like an unknown one. */
    private static UUID pathId(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
    }

    private static UUID uuidParam(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
    }
}
