package com.faircourt.rating.feedback;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Internal request from the gateway: the caller the gateway resolved (exactly one of {@code userId} for a member,
 * {@code attendanceId} for a guest), the match and the answer. The ids name the caller; they are never a claim of the
 * browser.
 */
public record GiveFeedbackRequest(
        UUID userId,
        UUID attendanceId,
        @NotNull UUID matchId,
        @NotNull FeedbackFit fit) {}
