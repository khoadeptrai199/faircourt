package com.faircourt.player.assessment;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Body of the internal route {@code POST /internal/v1/players/{playerId}/assessments} (Host skill assessment design
 * 3.2). playmatch-service has already validated it and resolved the host; the note rules are checked again by {@link
 * SkillAssessmentService}.
 */
public record RecordHostAssessmentRequest(
        @NotNull UUID gameId,
        @NotNull UUID reviewerUserId,
        @NotNull @Min(1) @Max(4) Integer band,
        @NotNull BandStatus bandStatus,
        String note) {}
