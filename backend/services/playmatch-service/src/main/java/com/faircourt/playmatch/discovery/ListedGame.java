package com.faircourt.playmatch.discovery;

import com.faircourt.playmatch.game.MatchFormat;
import com.faircourt.playmatch.game.PricePerPerson;
import java.time.Instant;

/**
 * One game in the public list (Game list design 3.1). Public audience only: the same kind of facts as the public game
 * page, never an internal id, host, names, counts, bands, attendance or match data.
 */
public record ListedGame(
        String publicCode,
        String title,
        Venue venue,
        Instant startsAt,
        Instant endsAt,
        int courtCount,
        MatchFormat matchFormat,
        int minSets,
        PricePerPerson pricePerPerson) {

    /** The venue's public facts; the browser computes distance from the coordinates. */
    public record Venue(String name, String area, String address, double latitude, double longitude) {}
}
