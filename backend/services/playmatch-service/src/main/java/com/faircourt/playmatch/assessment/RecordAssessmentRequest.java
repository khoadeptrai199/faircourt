package com.faircourt.playmatch.assessment;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Body of {@code POST /api/v1/host/games/{gameId}/assessments} (blueprint section 13). {@code attendanceId} names the
 * target player, never the caller. The note rules are checked by {@link AssessmentService}.
 */
public record RecordAssessmentRequest(
        @NotNull UUID attendanceId,
        @NotNull @Min(1) @Max(4) Integer band,
        @NotNull BandStatus bandStatus,
        String note) {}
