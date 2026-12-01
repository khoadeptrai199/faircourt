package com.faircourt.player.assessment;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records a host's observation: one {@code HOST} row in {@code skill_assessment} and the new level on {@code
 * player_profile}, in one transaction (blueprint sections 4, 12; Host skill assessment design 4). The profile row is
 * locked first, so an unknown player writes nothing. The note is never logged.
 */
@Service
public class SkillAssessmentService {

    static final int NOTE_MAX = 300;

    private final JdbcClient jdbc;
    private final Clock clock;

    public SkillAssessmentService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public HostAssessmentResult record(UUID playerId, RecordHostAssessmentRequest request) {
        String note = cleanNote(request.note());
        boolean known = jdbc.sql("SELECT id FROM player_profile WHERE id = :id FOR UPDATE")
                .param("id", playerId)
                .query(UUID.class)
                .optional()
                .isPresent();
        if (!known) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        jdbc.sql("""
                        INSERT INTO skill_assessment (id, player_id, game_id, source, reviewer_user_id, answers, band,
                                                      note, created_at)
                        VALUES (:id, :player, :game, 'HOST', :reviewer, NULL, :band, :note, :createdAt)""")
                .param("id", UUID.randomUUID())
                .param("player", playerId)
                .param("game", request.gameId())
                .param("reviewer", request.reviewerUserId())
                .param("band", request.band())
                .param("note", note)
                .param("createdAt", OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC))
                .update();
        jdbc.sql("UPDATE player_profile SET current_band = :band, band_status = :status WHERE id = :id")
                .param("band", request.band())
                .param("status", request.bandStatus().name())
                .param("id", playerId)
                .update();
        return new HostAssessmentResult(request.band(), request.bandStatus());
    }

    /**
     * Trimmed, at most 300 characters, no control characters except line breaks (design 3.1); an empty note is stored
     * as NULL. Same rule as playmatch-service's AssessmentService: keep the two identical.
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
}
