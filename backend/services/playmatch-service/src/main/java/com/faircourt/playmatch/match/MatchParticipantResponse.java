package com.faircourt.playmatch.match;

import java.util.UUID;

/**
 * Answer of the participant check to rating-service (Match-fit feedback design section 3.3): the caller's own
 * attendance id and the state of that match. Nothing about any other player.
 */
public record MatchParticipantResponse(UUID attendanceId, MatchState matchState) {}
