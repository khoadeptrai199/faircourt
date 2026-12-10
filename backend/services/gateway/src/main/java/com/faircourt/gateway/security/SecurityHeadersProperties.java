package com.faircourt.gateway.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the gateway's response headers and client address rule (Security baseline design 5.1 and 5.4).
 *
 * @param hsts send {@code Strict-Transport-Security} on every answer. Default {@code false}: browsers ignore HSTS over
 *     plain HTTP and it would be wrong on {@code localhost}; the deployed configuration turns it on.
 * @param trustedProxies CIDR ranges (or single addresses) of our own reverse proxies. Only a request whose socket
 *     address is inside one of them may carry a believed {@code X-Forwarded-For}. Default empty: forwarded headers are
 *     ignored.
 */
@ConfigurationProperties("faircourt.security")
public record SecurityHeadersProperties(boolean hsts, List<String> trustedProxies) {

    public SecurityHeadersProperties {
        trustedProxies = trustedProxies == null ? List.of() : List.copyOf(trustedProxies);
    }
}
