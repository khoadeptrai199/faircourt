package com.faircourt.playmatch.attendance;

import java.util.UUID;

/**
 * The caller's own most recently released match when it ended {@code FINISHED} (Match-fit feedback design section 3.2):
 * its id, number and court. The caller's own match only; no other player, team, band or attendance id.
 */
public record LastFinishedMatch(UUID matchId, int matchNo, int courtNo) {}
