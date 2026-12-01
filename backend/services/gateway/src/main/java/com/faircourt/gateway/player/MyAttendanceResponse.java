package com.faircourt.gateway.player;

import com.faircourt.gateway.guest.AttendanceState;

/**
 * Answer of {@code GET /api/v1/games/{gameId}/me}: only the caller's own state, the caller's unreleased match (number,
 * court and state) or {@code null}, and the caller's own finished match that still waits for a feedback answer or
 * {@code null} (blueprint section 13; Match-fit feedback design 3.2). No attendance id, name or band.
 */
public record MyAttendanceResponse(AttendanceState attendanceState, MyAssignment assignment, FeedbackDue feedbackDue) {}
