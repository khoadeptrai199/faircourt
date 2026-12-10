package com.faircourt.playmatch.assessment;

import com.faircourt.common.audit.AuditLog;
import com.faircourt.common.identity.CallerIdentity;
import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.playmatch.access.AccessPolicy;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /api/v1/host/games/{gameId}/assessments}: this game's host records a private observation and sets one
 * player's level (blueprint sections 4, 13; Host skill assessment design 3.1). Identity comes only from the gateway's
 * identity token; {@code attendanceId} in the body names the target.
 */
@RestController
public class HostAssessmentController {

    private final AssessmentService service;
    private final AccessPolicy policy;

    public HostAssessmentController(AssessmentService service, AccessPolicy policy) {
        this.service = service;
        this.policy = policy;
    }

    @PostMapping(value = "/api/v1/host/games/{gameId}/assessments", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<HostAssessmentResponse> record(
            @PathVariable String gameId, CallerIdentity caller, @RequestBody(required = false) String body) {
        // Order of answers: 401 here, then 404 (game id) and 403 inside the service, then 400 (body), 404, 409.
        CallerIdentity.Account account = policy.requireAccount(caller);
        UUID id = parse(gameId);
        // The successful write is audited by player-service, which stores the observation; only refusals here.
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(AuditLog.aroundRefusals(
                        AuditLog.Action.SKILL_ASSESS,
                        account.userId(),
                        id,
                        null,
                        () -> service.record(caller, id, body)));
    }

    /** A malformed game id is 404, like an unknown game. */
    private static UUID parse(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
    }
}
