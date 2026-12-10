package com.faircourt.auth.account;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cap on concurrent password checks (Security baseline, design 5.3; second half of L-26). BCrypt is deliberately
 * expensive, so a flood of verify calls must not use every thread and CPU.
 *
 * @param maxConcurrent how many password checks may run at once
 * @param maxWait how long a caller waits for a free slot before the request is refused with 503
 */
@ConfigurationProperties("faircourt.verify")
public record VerifyConcurrencyProperties(Integer maxConcurrent, Duration maxWait) {

    public VerifyConcurrencyProperties {
        if (maxConcurrent == null) {
            maxConcurrent = 8;
        }
        if (maxWait == null) {
            maxWait = Duration.ofSeconds(2);
        }
        if (maxConcurrent < 1) {
            throw new IllegalArgumentException("faircourt.verify.max-concurrent must be at least 1");
        }
    }
}
