package com.faircourt.playmatch.game;

import jakarta.validation.constraints.NotNull;

/** Body of {@code PATCH /api/v1/host/games/{gameId}/listing} (Game visibility design 3.2). */
public record SetListingRequest(@NotNull GameVisibility visibility) {}
