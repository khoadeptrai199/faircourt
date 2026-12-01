package com.faircourt.playmatch.venue;

import java.util.List;
import java.util.UUID;

/** Answer of {@code GET /api/v1/public/venues}: the active venues and their distinct areas (Game list design 3.2). */
public record PublicVenueResponse(List<Venue> venues, List<String> areas) {

    /** A venue is a public place; its id is what Create game sends as {@code venueId}. */
    public record Venue(UUID venueId, String name, String area, String address, double latitude, double longitude) {}
}
