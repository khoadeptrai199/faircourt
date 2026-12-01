package com.faircourt.playmatch.discovery;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.playmatch.game.MatchFormat;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The validated query of {@code GET /api/v1/public/games} (Game list design 3.1). {@link #parse} turns the raw query
 * parameters into the time window and the optional filters; every bad value is {@code 400 VALIDATION_FAILED}. Days and
 * times are in Ho Chi Minh City time.
 *
 * @param windowStart a game must end after this instant
 * @param windowEnd a game must start before this instant
 * @param startsAtOrAfter a game must start at or after this instant; null when no {@code from} was given
 * @param areas venue areas to match; empty = any area
 * @param format null = any format
 * @param maxPriceVnd null = any price
 */
public record DiscoveryFilter(
        Instant windowStart,
        Instant windowEnd,
        Instant startsAtOrAfter,
        List<String> areas,
        MatchFormat format,
        Integer maxPriceVnd) {

    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    static final int MAX_AREAS = 10;
    static final int AREA_MAX = 60;
    static final int MAX_PRICE_VND = 10_000_000;
    static final int DEFAULT_WINDOW_DAYS = 7;
    static final int LAST_DAY_AHEAD = 13;

    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern TIME = Pattern.compile("\\d{2}:\\d{2}");
    private static final Pattern NUMBER = Pattern.compile("\\d{1,8}");

    public DiscoveryFilter {
        areas = List.copyOf(areas);
    }

    /** Parses the raw parameters ({@code null} = not given). */
    public static DiscoveryFilter parse(
            String date, String from, String[] areaValues, String format, String maxPrice, Clock clock) {
        Instant now = clock.instant();
        Instant windowStart;
        Instant windowEnd;
        Instant startsAtOrAfter = null;
        if (date == null) {
            if (from != null) {
                throw invalid();
            }
            windowStart = now;
            windowEnd = now.plus(Duration.ofDays(DEFAULT_WINDOW_DAYS));
        } else {
            LocalDate day = parseDate(date);
            LocalDate today = now.atZone(ZONE).toLocalDate();
            if (day.isBefore(today) || day.isAfter(today.plusDays(LAST_DAY_AHEAD))) {
                throw invalid();
            }
            Instant dayStart = day.atStartOfDay(ZONE).toInstant();
            windowStart = now.isAfter(dayStart) ? now : dayStart;
            windowEnd = day.plusDays(1).atStartOfDay(ZONE).toInstant();
            if (from != null) {
                startsAtOrAfter = day.atTime(parseTime(from)).atZone(ZONE).toInstant();
            }
        }
        return new DiscoveryFilter(
                windowStart,
                windowEnd,
                startsAtOrAfter,
                parseAreas(areaValues),
                format == null ? null : parseFormat(format),
                maxPrice == null ? null : parsePrice(maxPrice));
    }

    private static LocalDate parseDate(String value) {
        if (!DATE.matcher(value).matches()) {
            throw invalid();
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw invalid();
        }
    }

    private static LocalTime parseTime(String value) {
        if (!TIME.matcher(value).matches()) {
            throw invalid();
        }
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException e) {
            throw invalid();
        }
    }

    private static List<String> parseAreas(String[] values) {
        if (values == null) {
            return List.of();
        }
        if (values.length > MAX_AREAS) {
            throw invalid();
        }
        return Arrays.stream(values)
                .map(value -> {
                    String area = value.strip();
                    if (area.isEmpty() || area.length() > AREA_MAX) {
                        throw invalid();
                    }
                    return area;
                })
                .toList();
    }

    private static MatchFormat parseFormat(String value) {
        try {
            return MatchFormat.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
    }

    private static int parsePrice(String value) {
        if (!NUMBER.matcher(value).matches()) {
            throw invalid();
        }
        int price = Integer.parseInt(value);
        if (price > MAX_PRICE_VND) {
            throw invalid();
        }
        return price;
    }

    private static ApiException invalid() {
        return new ApiException(ErrorCode.VALIDATION_FAILED);
    }
}
