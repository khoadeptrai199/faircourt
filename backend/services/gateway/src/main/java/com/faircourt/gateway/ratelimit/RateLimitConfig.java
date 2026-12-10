package com.faircourt.gateway.ratelimit;

import com.faircourt.gateway.security.SecurityHeadersProperties;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Beans of the rate-limit and client-address helpers (Security baseline design 5.3, 5.4). */
@Configuration
@EnableConfigurationProperties({RateLimitProperties.class, SecurityHeadersProperties.class})
public class RateLimitConfig {

    @Bean
    RateLimiter rateLimiter(Clock clock, RateLimitProperties properties) {
        return new RateLimiter(clock, properties.maxTrackedKeys());
    }

    @Bean
    ClientAddress clientAddress(SecurityHeadersProperties properties) {
        return new ClientAddress(properties.trustedProxies());
    }
}
