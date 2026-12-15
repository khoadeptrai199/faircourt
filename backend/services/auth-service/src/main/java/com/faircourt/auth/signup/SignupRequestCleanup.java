package com.faircourt.auth.signup;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Hourly cleanup of {@code signup_request} rows older than 24 hours (Public signup design 4; owner 2026-12-15, review
 * round 1). The prune that runs at each code request stays; this makes the 24 hour limit hold when nobody asks for a
 * code. Only a count is logged.
 */
@Component
@EnableScheduling
public class SignupRequestCleanup {

    /** Hours between two runs (fixed delay). The first run is one interval after startup. */
    static final long EVERY_HOURS = 1;

    private static final Logger log = LoggerFactory.getLogger(SignupRequestCleanup.class);

    private final JdbcClient jdbc;
    private final Clock clock;

    public SignupRequestCleanup(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = EVERY_HOURS, initialDelay = EVERY_HOURS, timeUnit = TimeUnit.HOURS)
    public void run() {
        deleteOlderThanKeepWindow();
    }

    /** Deletes the rows created more than {@link SignupService#KEEP_ROWS} ago; returns how many. */
    int deleteOlderThanKeepWindow() {
        OffsetDateTime cutoff =
                OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).minus(SignupService.KEEP_ROWS);
        int deleted = jdbc.sql("DELETE FROM signup_request WHERE created_at < :cutoff")
                .param("cutoff", cutoff)
                .update();
        log.info("signup.cleanup deleted={}", deleted);
        return deleted;
    }
}
