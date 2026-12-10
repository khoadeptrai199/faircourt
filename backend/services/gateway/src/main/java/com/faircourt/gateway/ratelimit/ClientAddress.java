package com.faircourt.gateway.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Decides which address counts as "the client" (Security baseline design 5.4). It is the socket address, unless the
 * socket address is inside one of the configured trusted proxy ranges; then it is the last address in
 * {@code X-Forwarded-For} that is not itself a trusted proxy. With no trusted proxy configured (the default) a forwarded
 * header is ignored, so nobody can fake an address to escape a limit. One place decides; Tomcat's own forwarded-header
 * handling stays off.
 *
 * <p>Fails towards the socket address: an unreadable forwarded entry, or a chain made only of trusted proxies, gives the
 * socket address.
 */
public final class ClientAddress {

    /** Dotted-decimal IPv4 with exactly four parts; the legacy short forms ("1.2", "0x7f.1") are not accepted. */
    private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");

    /** IPv6 characters only; a hostname never matches because it has no colon. */
    private static final Pattern IPV6 = Pattern.compile("[0-9A-Fa-f:.]*:[0-9A-Fa-f:.]*");

    /** One CIDR range: network bytes and prefix length in bits. */
    private record Range(byte[] network, int prefixBits) {

        boolean contains(byte[] address) {
            if (address.length != network.length) {
                return false;
            }
            int fullBytes = prefixBits / 8;
            for (int i = 0; i < fullBytes; i++) {
                if (address[i] != network[i]) {
                    return false;
                }
            }
            int rest = prefixBits % 8;
            if (rest == 0) {
                return true;
            }
            int mask = (0xFF << (8 - rest)) & 0xFF;
            return (address[fullBytes] & mask) == (network[fullBytes] & mask);
        }
    }

    private final List<Range> trusted;

    /** @throws IllegalArgumentException when an entry is not an address or CIDR range (fail at startup) */
    public ClientAddress(List<String> trustedProxies) {
        List<Range> ranges = new ArrayList<>();
        for (String entry : trustedProxies) {
            if (!entry.isBlank()) {
                ranges.add(parseRange(entry.strip()));
            }
        }
        this.trusted = Collections.unmodifiableList(ranges);
    }

    public String resolve(HttpServletRequest request) {
        List<String> headers = Collections.list(request.getHeaders("X-Forwarded-For"));
        return resolve(request.getRemoteAddr(), String.join(",", headers));
    }

    /**
     * @param remoteAddress the socket address
     * @param forwardedFor the {@code X-Forwarded-For} value(s) joined by commas, or null/empty
     */
    public String resolve(String remoteAddress, String forwardedFor) {
        byte[] remote = parseLiteral(remoteAddress);
        if (remote == null || !isTrusted(remote) || forwardedFor == null || forwardedFor.isBlank()) {
            return remoteAddress;
        }
        String[] entries = forwardedFor.split(",");
        for (int i = entries.length - 1; i >= 0; i--) {
            String entry = entries[i].strip();
            byte[] bytes = parseLiteral(entry);
            if (bytes == null) {
                return remoteAddress;
            }
            if (!isTrusted(bytes)) {
                return entry;
            }
        }
        return remoteAddress;
    }

    /**
     * The address cut down for log lines and the known-good map: IPv4 to its /24, IPv6 to its /48 (Security baseline
     * design 5.3, blueprint section 7: no more personal data than needed).
     */
    public static String truncate(String address) {
        byte[] bytes = parseLiteral(address);
        if (bytes == null) {
            return "unknown";
        }
        if (bytes.length == 4) {
            return (bytes[0] & 0xFF) + "." + (bytes[1] & 0xFF) + "." + (bytes[2] & 0xFF) + ".0/24";
        }
        return String.format(
                "%02x%02x:%02x%02x:%02x%02x::/48", bytes[0], bytes[1], bytes[2], bytes[3], bytes[4], bytes[5]);
    }

    private boolean isTrusted(byte[] address) {
        return trusted.stream().anyMatch(range -> range.contains(address));
    }

    private static Range parseRange(String entry) {
        int slash = entry.indexOf('/');
        String host = slash < 0 ? entry : entry.substring(0, slash);
        byte[] network = parseLiteral(host);
        if (network == null) {
            throw new IllegalArgumentException("Not an IP address or CIDR range: " + entry);
        }
        int maxBits = network.length * 8;
        int bits = maxBits;
        if (slash >= 0) {
            try {
                bits = Integer.parseInt(entry.substring(slash + 1));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Not an IP address or CIDR range: " + entry, e);
            }
            if (bits < 0 || bits > maxBits) {
                throw new IllegalArgumentException("Prefix length out of range: " + entry);
            }
        }
        return new Range(network, bits);
    }

    /**
     * The bytes of an IP address literal, or null. Never does a DNS lookup: the text must first look like an IPv4 or
     * IPv6 literal, and {@link InetAddress#ofLiteral(String)} (unlike {@code getByName}) has no name-resolution path
     * at all; it throws for anything that is not a literal.
     */
    private static byte[] parseLiteral(String text) {
        if (text == null || !(IPV4.matcher(text).matches() || IPV6.matcher(text).matches())) {
            return null;
        }
        try {
            return InetAddress.ofLiteral(text).getAddress();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
