package com.faircourt.playmatch.game;

import jakarta.validation.constraints.NotNull;

/** Body of {@code PATCH /api/v1/host/games/{gameId}/listing} (Game list design 3.4). */
public record SetListingRequest(@NotNull Boolean listed) {}
