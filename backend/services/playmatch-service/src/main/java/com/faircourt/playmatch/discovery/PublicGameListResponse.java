package com.faircourt.playmatch.discovery;

import java.util.List;

/** Answer of {@code GET /api/v1/public/games}: at most 100 games; {@code more} is true when others matched too. */
public record PublicGameListResponse(List<ListedGame> games, boolean more) {}
