package com.faircourt.playmatch.assessment;

import java.util.UUID;

/** Answer of the host's assessment: host audience only; the note is not echoed. */
public record HostAssessmentResponse(UUID attendanceId, int band, BandStatus bandStatus) {}
