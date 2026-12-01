package com.faircourt.playmatch.venue;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Read projection of the venue list (AD-02): active venues only, sorted in Java so the order never depends on collation. */
@Component
public class VenueQuery {

    private final JdbcClient jdbc;

    public VenueQuery(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PublicVenueResponse active() {
        List<PublicVenueResponse.Venue> venues = jdbc
                .sql("""
                        SELECT id, name, area, address, latitude, longitude
                        FROM venue
                        WHERE active""")
                .query((rs, rowNum) -> new PublicVenueResponse.Venue(
                        rs.getObject("id", UUID.class),
                        rs.getString("name"),
                        rs.getString("area"),
                        rs.getString("address"),
                        rs.getDouble("latitude"),
                        rs.getDouble("longitude")))
                .list()
                .stream()
                .sorted(Comparator.comparing(PublicVenueResponse.Venue::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(PublicVenueResponse.Venue::venueId))
                .toList();
        List<String> areas = venues.stream()
                .map(PublicVenueResponse.Venue::area)
                .distinct()
                .sorted()
                .toList();
        return new PublicVenueResponse(venues, areas);
    }
}
