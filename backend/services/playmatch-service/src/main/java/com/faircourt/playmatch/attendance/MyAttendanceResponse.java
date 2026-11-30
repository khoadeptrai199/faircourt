package com.faircourt.playmatch.attendance;

import java.util.UUID;

/**
 * Answer of the own-attendance read to the gateway: the caller's own state and, while the caller is in an unreleased
 * match, that match's number, court and state; {@code null} otherwise (blueprint section 13). Also the caller's own
 * {@code attendanceId} (for the gateway only, never sent to the browser) and {@code lastFinishedMatch}: the caller's
 * latest released match if it is {@code FINISHED} and the caller has no unreleased match, else {@code null}
 * (Match-fit feedback design section 3.2).
 */
public record MyAttendanceResponse(
        AttendanceState attendanceState,
        MyAssignment assignment,
        UUID attendanceId,
        LastFinishedMatch lastFinishedMatch) {}
