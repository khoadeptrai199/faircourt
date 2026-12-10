package com.faircourt.common.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.faircourt.common.testsupport.AuditCapture;
import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.common.web.RequestIdFilter;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class AuditLogTest {

    private final UUID actor = UUID.randomUUID();
    private final UUID game = UUID.randomUUID();
    private final UUID target = UUID.randomUUID();
    private AuditCapture capture;

    @BeforeEach
    void startCapture() {
        capture = new AuditCapture();
        MDC.put(RequestIdFilter.MDC_KEY, "req-42");
    }

    @AfterEach
    void stopCapture() {
        capture.close();
        MDC.remove(RequestIdFilter.MDC_KEY);
    }

    @Test
    void recordWritesExactlyTheAgreedFieldsInOrder() {
        AuditLog.record(AuditLog.Action.ATTENDANCE_APPROVE, actor, game, target, AuditLog.Outcome.OK);

        assertThat(capture.lines())
                .containsExactly("action=ATTENDANCE_APPROVE actor=" + actor + " game=" + game + " target=" + target
                        + " outcome=OK requestId=req-42");
    }

    @Test
    void missingGameOrTargetIsWrittenAsDash() {
        AuditLog.record(AuditLog.Action.GAME_CREATE, actor, null, null, AuditLog.Outcome.DENIED);

        assertThat(capture.lines())
                .containsExactly(
                        "action=GAME_CREATE actor=" + actor + " game=- target=- outcome=DENIED requestId=req-42");
    }

    @Test
    void successIsLoggedAsOkAndTheResultIsReturned() {
        String result = AuditLog.around(AuditLog.Action.MATCH_START, actor, game, target, () -> "done");

        assertThat(result).isEqualTo("done");
        assertThat(capture.lines())
                .singleElement()
                .asString()
                .contains("action=MATCH_START")
                .contains("outcome=OK");
    }

    @Test
    void forbiddenIsLoggedAsDeniedAndTheSameExceptionIsRethrown() {
        ApiException forbidden = new ApiException(ErrorCode.FORBIDDEN);

        assertThatThrownBy(() -> AuditLog.around(AuditLog.Action.MATCH_START, actor, game, target, () -> {
                    throw forbidden;
                }))
                .isSameAs(forbidden);
        assertThat(capture.lines()).singleElement().asString().contains("outcome=DENIED");
    }

    @Test
    void stateAndMatchConflictsAreLoggedAsConflict() {
        for (ErrorCode code : new ErrorCode[] {ErrorCode.STATE_CONFLICT, ErrorCode.MATCH_CONFLICT}) {
            capture.clear();

            assertThatThrownBy(() -> AuditLog.around(AuditLog.Action.MATCH_CONFIRM, actor, game, null, () -> {
                        throw new ApiException(code);
                    }))
                    .isInstanceOf(ApiException.class);
            assertThat(capture.lines()).singleElement().asString().contains("outcome=CONFLICT");
        }
    }

    @Test
    void otherFailuresAreNotAuditedAndStillPropagate() {
        for (ErrorCode code : new ErrorCode[] {ErrorCode.NOT_FOUND, ErrorCode.VALIDATION_FAILED}) {
            assertThatThrownBy(() -> AuditLog.around(AuditLog.Action.MATCH_START, actor, game, target, () -> {
                        throw new ApiException(code);
                    }))
                    .isInstanceOf(ApiException.class);
        }
        assertThatThrownBy(() -> AuditLog.around(AuditLog.Action.MATCH_START, actor, game, target, () -> {
                    throw new IllegalStateException("boom");
                }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(capture.lines()).isEmpty();
    }

    @Test
    void creatingHelpersReadTheNewIdFromTheResult() {
        UUID newGame = UUID.randomUUID();
        UUID newMatch = UUID.randomUUID();

        AuditLog.aroundCreatingGame(AuditLog.Action.GAME_CREATE, actor, () -> newGame, id -> id);
        AuditLog.aroundCreatingTarget(AuditLog.Action.MATCH_CONFIRM, actor, game, () -> newMatch, id -> id);

        assertThat(capture.lines())
                .containsExactly(
                        "action=GAME_CREATE actor=" + actor + " game=" + newGame
                                + " target=- outcome=OK requestId=req-42",
                        "action=MATCH_CONFIRM actor=" + actor + " game=" + game + " target=" + newMatch
                                + " outcome=OK requestId=req-42");
    }

    @Test
    void refusalsOnlyVariantWritesNothingOnSuccess() {
        AuditLog.aroundRefusals(AuditLog.Action.SKILL_ASSESS, actor, game, null, () -> "ok");
        assertThat(capture.lines()).isEmpty();

        assertThatThrownBy(() -> AuditLog.aroundRefusals(AuditLog.Action.SKILL_ASSESS, actor, game, null, () -> {
                    throw new ApiException(ErrorCode.FORBIDDEN);
                }))
                .isInstanceOf(ApiException.class);
        assertThat(capture.lines()).singleElement().asString().contains("outcome=DENIED");
    }

    @Test
    void lineHoldsOnlyIdsAndEnumValues() {
        AuditLog.record(AuditLog.Action.SKILL_ASSESS, actor, game, target, AuditLog.Outcome.OK);

        assertThat(capture.lines()).singleElement().asString().matches("([A-Z_a-z]+=[A-Za-z0-9_-]+ ?)+");
    }
}
