package com.faircourt.playmatch.venue;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/v1/public/venues}: anyone; the active venues and their areas (Game list design 3.2). */
@RestController
public class PublicVenueController {

    private final VenueQuery query;

    public PublicVenueController(VenueQuery query) {
        this.query = query;
    }

    @GetMapping("/api/v1/public/venues")
    public PublicVenueResponse list() {
        return query.active();
    }
}
