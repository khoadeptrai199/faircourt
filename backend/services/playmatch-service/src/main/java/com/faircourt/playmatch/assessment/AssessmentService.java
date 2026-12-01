package com.faircourt.playmatch.assessment;

import com.faircourt.common.identity.CallerIdentity;
import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.playmatch.access.AccessPolicy;
import com.faircourt.playmatch.attendance.AttendanceState;
import com.faircourt.playmatch.game.GameState;
import com.faircourt.playmatch.guest.PlayerClient;
import jakarta.validation.Validator;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * The host's skill assessment (blueprint sections 4, 13; Host skill assessment design 3, 4): checks the host, the game
 * and the attendance, then asks player-service to store the observation and update the level. Nothing is written in
 * this service, so there is no transaction and nothing to compensate; the write is not retried (AD-15). The note is
 * never logged.
 */
@Service
public class AssessmentService {

    static final int NOTE_MAX = 300;

    private final JdbcClient jdbc;
    private final AccessPolicy policy;
    private final PlayerClient players;
    private final JsonMapper mapper;
    private final Validator validator;

    public AssessmentService(
            JdbcClient jdbc, AccessPolicy policy, PlayerClient players, JsonMapper mapper, Validator validator) {
        this.jdbc = jdbc;
        this.policy = policy;
        this.players = players;
        this.mapper = mapper;
        this.validator = validator;
    }

    public HostAssessmentResponse record(CallerIdentity caller, UUID gameId, String body) {
        CallerIdentity.Account host = policy.requireHost(caller, gameId);
        RecordAssessmentRequest request = parseBody(body);
        String note = cleanNote(request.note());

        GameState game = jdbc.sql("SELECT state FROM game WHERE id = :gameId")
                .param("gameId", gameId)
                .query((rs, n) -> GameState.valueOf(rs.getString("state")))
                .optional()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        if (game == GameState.CLOSED) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "This game is closed.");
        }
        Row row = jdbc.sql("SELECT player_id, state FROM attendance WHERE id = :attendanceId AND game_id = :gameId")
                .param("attendanceId", request.attendanceId())
                .param("gameId", gameId)
                .query((rs, n) ->
                        new Row(rs.getObject("player_id", UUID.class), AttendanceState.valueOf(rs.getString("state"))))
                .optional()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        if (row.state() == AttendanceState.LEFT) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "This player has left the game.");
        }

        PlayerClient.Assessed assessed = players.recordAssessment(
                row.playerId(), gameId, host.userId(), request.band(), request.bandStatus(), note);
        return new HostAssessmentResponse(request.attendanceId(), assessed.band(), assessed.bandStatus());
    }

    /** Reads and validates the raw body after the host check, so 401 / 404 / 403 come before 400. */
    private RecordAssessmentRequest parseBody(String body) {
        if (body == null || body.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        RecordAssessmentRequest request;
        try {
            request = mapper.readValue(body, RecordAssessmentRequest.class);
        } catch (JacksonException e) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        if (request == null || !validator.validate(request).isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        return request;
    }

    /**
     * Trimmed, at most 300 characters, no control characters except line breaks (design 3.1); an empty note is sent as
     * absent. Same rule as player-service's SkillAssessmentService: keep the two identical.
     */
    static String cleanNote(String note) {
        if (note == null) {
            return null;
        }
        String clean = note.strip();
        if (clean.length() > NOTE_MAX
                || clean.chars().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r')) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        return clean.isEmpty() ? null : clean;
    }

    private record Row(UUID playerId, AttendanceState state) {}
}
