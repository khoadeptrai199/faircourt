package com.faircourt.player.assessment;

import com.faircourt.common.audit.AuditLog;
import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import jakarta.validation.Valid;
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
 * {@code POST /internal/v1/players/{playerId}/assessments}: internal route, called only by playmatch-service over the
 * private Compose network (AD-15; Host skill assessment design 3.2). Stores the host's observation and updates the
 * profile's level in one transaction.
 */
@RestController
public class HostAssessmentInternalController {

    private final SkillAssessmentService service;

    public HostAssessmentInternalController(SkillAssessmentService service) {
        this.service = service;
    }

    @PostMapping(value = "/internal/v1/players/{playerId}/assessments", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<HostAssessmentResult> record(
            @PathVariable String playerId, @Valid @RequestBody RecordHostAssessmentRequest request) {
        UUID player = parse(playerId);
        HostAssessmentResult result = service.record(player, request);
        // After the service's transaction has committed. Ids and enum values only: no note, no band.
        AuditLog.record(
                AuditLog.Action.SKILL_ASSESS, request.reviewerUserId(), request.gameId(), player, AuditLog.Outcome.OK);
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(result);
    }

    /** A malformed player id is 404, like an unknown one. */
    private static UUID parse(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
    }
}
