package com.faircourt.common.audit;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.common.web.RequestIdFilter;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One log line per host mutation (Security baseline design 5.5, blueprint sections 7, 15). Logger name {@code audit};
 * the line is
 *
 * <pre>action=&lt;ACTION&gt; actor=&lt;userId&gt; game=&lt;gameId&gt; target=&lt;id|-&gt; outcome=&lt;OK|DENIED|CONFLICT&gt; requestId=&lt;id&gt;</pre>
 *
 * Only ids and enum values are written: never a name, email, band, note, token, cookie or client address. The request
 * ID comes from the MDC that {@link RequestIdFilter} fills.
 *
 * <p>The {@code around} helpers are meant to wrap a call that runs its own transaction (a {@code @Transactional}
 * service method), so the line is written after the commit or rollback has been decided. They never swallow an
 * exception: the original one is rethrown unchanged, so no answer, status code or rollback changes.
 */
public final class AuditLog {

    private static final Logger LOG = LoggerFactory.getLogger("audit");

    private AuditLog() {}

    /** What was done. Constants are the {@code action=} values of the line. */
    public enum Action {
        GAME_CREATE,
        GAME_LISTING_SET,
        ATTENDANCE_APPROVE,
        /** Reject a pending guest or mark a player as left: both are the same request, so one action. */
        ATTENDANCE_LEAVE,
        MATCH_CONFIRM,
        MATCH_START,
        MATCH_FINISH,
        MATCH_CANCEL,
        SKILL_ASSESS
    }

    /** How the attempt ended. */
    public enum Outcome {
        OK,
        DENIED,
        CONFLICT
    }

    /** Writes one line. A null game or target is written as {@code -}. */
    public static void record(Action action, UUID actor, UUID game, UUID target, Outcome outcome) {
        LOG.info(
                "action={} actor={} game={} target={} outcome={} requestId={}",
                action,
                id(actor),
                id(game),
                id(target),
                outcome,
                RequestIdFilter.currentRequestId());
    }

    /** Runs {@code command}; logs {@code OK} on success, {@code DENIED} on 403, {@code CONFLICT} on 409. */
    public static <T> T around(Action action, UUID actor, UUID game, UUID target, Supplier<T> command) {
        return run(action, actor, game, target, command, null, null, true);
    }

    /** Like {@link #around} for a command that creates the target: its id is read from the result. */
    public static <T> T aroundCreatingTarget(
            Action action, UUID actor, UUID game, Supplier<T> command, Function<T, UUID> targetOf) {
        return run(action, actor, game, null, command, null, targetOf, true);
    }

    /** Like {@link #around} for a command that creates the game: its id is read from the result. */
    public static <T> T aroundCreatingGame(Action action, UUID actor, Supplier<T> command, Function<T, UUID> gameOf) {
        return run(action, actor, null, null, command, gameOf, null, true);
    }

    /**
     * Logs only {@code DENIED} and {@code CONFLICT}. For a command whose successful write is logged by the service
     * that performs it, so one action never produces two {@code OK} lines.
     */
    public static <T> T aroundRefusals(Action action, UUID actor, UUID game, UUID target, Supplier<T> command) {
        return run(action, actor, game, target, command, null, null, false);
    }

    private static <T> T run(
            Action action,
            UUID actor,
            UUID game,
            UUID target,
            Supplier<T> command,
            Function<T, UUID> gameOf,
            Function<T, UUID> targetOf,
            boolean logOk) {
        T result;
        try {
            result = command.get();
        } catch (ApiException e) {
            Outcome outcome = refusal(e.code());
            if (outcome != null) {
                record(action, actor, game, target, outcome);
            }
            throw e;
        }
        if (logOk) {
            record(
                    action,
                    actor,
                    gameOf == null ? game : gameOf.apply(result),
                    targetOf == null ? target : targetOf.apply(result),
                    Outcome.OK);
        }
        return result;
    }

    /** Only a refused host check and a refused state change are audited; 400, 401, 404 and 503 are not. */
    static Outcome refusal(ErrorCode code) {
        return switch (code) {
            case FORBIDDEN -> Outcome.DENIED;
            case STATE_CONFLICT, MATCH_CONFLICT -> Outcome.CONFLICT;
            default -> null;
        };
    }

    private static String id(UUID value) {
        return value == null ? "-" : value.toString();
    }
}
