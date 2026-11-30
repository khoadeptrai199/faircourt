package com.faircourt.rating.feedback;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.rating.playmatch.MatchState;
import com.faircourt.rating.playmatch.PlaymatchClient;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stores one match-fit answer (Match-fit feedback design sections 4, 5). First playmatch-service is asked whether the
 * caller was in that match of that game and what state the match is in (remote call, outside any database
 * transaction, never retried); only a {@code FINISHED} match takes an answer. Then one insert in one transaction: the
 * primary key (match, attendance) is the "one answer per player per match" guard, so a second or parallel answer
 * inserts nothing and becomes {@code STATE_CONFLICT}. The answer ({@code fit}) is never logged.
 */
@Service
public class FeedbackService {

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final PlaymatchClient playmatch;
    private final Clock clock;

    public FeedbackService(JdbcClient jdbc, TransactionTemplate tx, PlaymatchClient playmatch, Clock clock) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.playmatch = playmatch;
        this.clock = clock;
    }

    public FeedbackResponse give(UUID gameId, GiveFeedbackRequest request) {
        PlaymatchClient.Participant participant =
                playmatch.participant(gameId, request.matchId(), request.userId(), request.attendanceId());
        if (participant.matchState() != MatchState.FINISHED) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }
        Integer inserted = tx.execute(status -> jdbc.sql("""
								INSERT INTO match_feedback (match_id, attendance_id, fit, created_at)
								VALUES (:match, :attendance, :fit, :createdAt)
								ON CONFLICT (match_id, attendance_id) DO NOTHING""")
                .param("match", request.matchId())
                .param("attendance", participant.attendanceId())
                .param("fit", request.fit().name())
                .param("createdAt", OffsetDateTime.now(clock))
                .update());
        if (inserted == null || inserted != 1) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }
        return new FeedbackResponse(request.fit());
    }
}
