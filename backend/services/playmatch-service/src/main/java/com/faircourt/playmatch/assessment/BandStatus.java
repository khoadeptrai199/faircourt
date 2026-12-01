package com.faircourt.playmatch.assessment;

/**
 * Evidence status a host can give to a level (blueprint section 4). {@code SELF_REPORTED} comes only from the guest
 * questionnaire, so it is not accepted here; constants equal player-service's values.
 */
public enum BandStatus {
    OBSERVED,
    CONFIRMED
}
