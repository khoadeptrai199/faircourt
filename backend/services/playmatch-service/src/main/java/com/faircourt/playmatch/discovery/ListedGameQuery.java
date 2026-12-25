package com.faircourt.playmatch.discovery;

import com.faircourt.playmatch.game.GameVisibility;
import com.faircourt.playmatch.game.MatchFormat;
import com.faircourt.playmatch.game.PricePerPerson;
import com.faircourt.playmatch.game.PriceRange;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Read projection for the public game list (AD-02): only allowlisted columns of open games that have not ended and whose
 * level is one of {@code levels} (chosen from the caller kind). The same URL answers per caller; that is safe only
 * because every {@code /api/} answer is {@code no-store} (gateway); {@code Vary: Cookie} would be needed if that ever
 * changes (Game visibility design section 8).
 * The WHERE clause is built from fixed fragments; every value is a named parameter.
 */
@Component
public class ListedGameQuery {

    static final int LIMIT = 100;

    private final JdbcClient jdbc;

    public ListedGameQuery(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PublicGameListResponse find(DiscoveryFilter filter, Set<GameVisibility> levels) {
        StringBuilder sql = new StringBuilder("""
                SELECT g.public_code, g.title, v.name AS venue_name, v.area, v.address, v.latitude, v.longitude,
                       g.starts_at, g.ends_at, g.court_count, g.match_format, g.min_sets,
                       g.price_male_min_vnd, g.price_male_max_vnd, g.price_female_min_vnd, g.price_female_max_vnd
                FROM game g
                JOIN venue v ON v.id = g.venue_id
                WHERE g.visibility IN (:levels) AND g.state = 'OPEN' AND v.active
                  AND g.ends_at > :windowStart AND g.starts_at < :windowEnd
                """);
        if (filter.startsAtOrAfter() != null) {
            sql.append("  AND g.starts_at >= :startsAtOrAfter\n");
        }
        if (!filter.areas().isEmpty()) {
            sql.append("  AND v.area IN (:areas)\n");
        }
        if (filter.format() != null) {
            sql.append("  AND g.match_format = :format\n");
        }
        if (filter.maxPriceVnd() != null) {
            // No price set: shown. Otherwise either line's lower bound within the limit (gender is not stored, OD-18).
            sql.append("""
                      AND ((g.price_male_min_vnd IS NULL AND g.price_male_max_vnd IS NULL
                            AND g.price_female_min_vnd IS NULL AND g.price_female_max_vnd IS NULL)
                           OR COALESCE(g.price_male_min_vnd, g.price_male_max_vnd) <= :maxPrice
                           OR COALESCE(g.price_female_min_vnd, g.price_female_max_vnd) <= :maxPrice)
                    """);
        }
        sql.append("ORDER BY g.starts_at, g.public_code\nLIMIT ").append(LIMIT + 1);

        JdbcClient.StatementSpec statement = jdbc.sql(sql.toString())
                .param("levels", levels.stream().map(GameVisibility::name).toList())
                .param("windowStart", OffsetDateTime.ofInstant(filter.windowStart(), DiscoveryFilter.ZONE))
                .param("windowEnd", OffsetDateTime.ofInstant(filter.windowEnd(), DiscoveryFilter.ZONE));
        if (filter.startsAtOrAfter() != null) {
            statement.param(
                    "startsAtOrAfter", OffsetDateTime.ofInstant(filter.startsAtOrAfter(), DiscoveryFilter.ZONE));
        }
        if (!filter.areas().isEmpty()) {
            statement.param("areas", filter.areas());
        }
        if (filter.format() != null) {
            statement.param("format", filter.format().name());
        }
        if (filter.maxPriceVnd() != null) {
            statement.param("maxPrice", filter.maxPriceVnd());
        }
        List<ListedGame> rows = statement
                .query((rs, rowNum) -> new ListedGame(
                        rs.getString("public_code"),
                        rs.getString("title"),
                        new ListedGame.Venue(
                                rs.getString("venue_name"),
                                rs.getString("area"),
                                rs.getString("address"),
                                rs.getDouble("latitude"),
                                rs.getDouble("longitude")),
                        rs.getObject("starts_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("ends_at", OffsetDateTime.class).toInstant(),
                        rs.getInt("court_count"),
                        MatchFormat.valueOf(rs.getString("match_format")),
                        rs.getInt("min_sets"),
                        price(
                                range(
                                        rs.getObject("price_male_min_vnd", Integer.class),
                                        rs.getObject("price_male_max_vnd", Integer.class)),
                                range(
                                        rs.getObject("price_female_min_vnd", Integer.class),
                                        rs.getObject("price_female_max_vnd", Integer.class)))))
                .list();
        boolean more = rows.size() > LIMIT;
        return new PublicGameListResponse(more ? rows.subList(0, LIMIT) : rows, more);
    }

    /** Same rule as the public game page: null when no bound is set; one bound alone is used as both. */
    private static PriceRange range(Integer min, Integer max) {
        if (min == null && max == null) {
            return null;
        }
        return new PriceRange(min != null ? min : max, max != null ? max : min);
    }

    private static PricePerPerson price(PriceRange male, PriceRange female) {
        return male == null && female == null ? null : new PricePerPerson(male, female);
    }
}
