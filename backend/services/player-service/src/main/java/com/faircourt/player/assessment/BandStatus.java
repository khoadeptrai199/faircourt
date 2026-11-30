package com.faircourt.player.assessment;

/**
 * Evidence status a host can give to a level (blueprint section 4). {@code SELF_REPORTED} comes only from the guest
 * questionnaire, so it is not accepted here; constants equal the DB check values.
 */
public enum BandStatus {
    OBSERVED,
    CONFIRMED
}
