package com.faircourt.rating.playmatch;

/** State of a match as playmatch-service reports it; the names equal its database check values. */
public enum MatchState {
    PLANNED,
    ACTIVE,
    FINISHED,
    CANCELLED
}
