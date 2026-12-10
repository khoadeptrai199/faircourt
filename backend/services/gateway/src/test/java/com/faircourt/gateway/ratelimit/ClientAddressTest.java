package com.faircourt.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class ClientAddressTest {

    @Test
    void withNoTrustedProxyAForwardedHeaderIsIgnored() {
        ClientAddress address = new ClientAddress(List.of());

        assertThat(address.resolve("10.0.0.5", "1.2.3.4")).isEqualTo("10.0.0.5");
    }

    @Test
    void aForwardedHeaderFromAnAddressOutsideTheTrustedRangesIsIgnored() {
        ClientAddress address = new ClientAddress(List.of("10.0.0.0/8"));

        assertThat(address.resolve("192.0.2.9", "1.2.3.4")).isEqualTo("192.0.2.9");
    }

    @Test
    void theLastForwardedAddressThatIsNotATrustedProxyIsTheClient() {
        ClientAddress address = new ClientAddress(List.of("10.0.0.0/8"));

        assertThat(address.resolve("10.0.0.5", "1.2.3.4, 10.0.0.9")).isEqualTo("1.2.3.4");
    }

    @Test
    void aClientThatPutsAFakeAddressFirstDoesNotChooseItsOwnKey() {
        ClientAddress address = new ClientAddress(List.of("10.0.0.0/8"));

        // The proxy appended the real client (203.0.113.7) after the value the client sent itself.
        assertThat(address.resolve("10.0.0.5", "6.6.6.6, 203.0.113.7")).isEqualTo("203.0.113.7");
    }

    @Test
    void severalForwardedHeaderLinesJoinedWithCommasAreReadAsOneChain() {
        ClientAddress address = new ClientAddress(List.of("10.0.0.0/8"));

        assertThat(address.resolve("10.0.0.5", "1.2.3.4,10.0.0.7,10.0.0.9")).isEqualTo("1.2.3.4");
    }

    @Test
    void anUnreadableForwardedEntryOrAChainOfOnlyProxiesGivesTheSocketAddress() {
        ClientAddress address = new ClientAddress(List.of("10.0.0.0/8"));

        assertThat(address.resolve("10.0.0.5", "garbage")).isEqualTo("10.0.0.5");
        assertThat(address.resolve("10.0.0.5", "10.1.1.1, 10.2.2.2")).isEqualTo("10.0.0.5");
        assertThat(address.resolve("10.0.0.5", "")).isEqualTo("10.0.0.5");
        assertThat(address.resolve("10.0.0.5", null)).isEqualTo("10.0.0.5");
    }

    @Test
    void ipv6RangesAndSingleAddressesAreMatched() {
        ClientAddress address = new ClientAddress(List.of("fd00::/8", "192.0.2.1"));

        assertThat(address.resolve("fd12::1", "2001:db8::5")).isEqualTo("2001:db8::5");
        assertThat(address.resolve("192.0.2.1", "1.2.3.4")).isEqualTo("1.2.3.4");
        assertThat(address.resolve("192.0.2.2", "1.2.3.4")).isEqualTo("192.0.2.2");
    }

    @Test
    void anInvalidTrustedProxyEntryFailsAtStartup() {
        assertThatThrownBy(() -> new ClientAddress(List.of("not-an-ip"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ClientAddress(List.of("10.0.0.0/40")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aHostnameShapedOrGarbageValueIsNeverAnAddressSoNothingIsResolved() {
        ClientAddress address = new ClientAddress(List.of("10.0.0.0/8"));

        // "beef.dead.cc" only has hex characters and dots; getByName would have asked a DNS server for it.
        for (String value : new String[] {
            "beef.dead.cc",
            "localhost",
            "example.com",
            "1.2.3",
            "0x7f.1",
            "::g",
            "1.2.3.4.5",
            "999.1.1.1",
            "1.2.3.4%eth0",
            "  ",
            ""
        }) {
            assertThat(address.resolve("10.0.0.5", value)).as(value).isEqualTo("10.0.0.5");
            assertThat(ClientAddress.truncate(value)).as(value).isEqualTo("unknown");
        }
        assertThat(address.resolve("beef.dead.cc", "1.2.3.4")).isEqualTo("beef.dead.cc");
        assertThatThrownBy(() -> new ClientAddress(List.of("beef.dead.cc")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(ClientAddress.truncate(null)).isEqualTo("unknown");
    }

    @Test
    void truncationKeepsTheIpv4Slash24AndTheIpv6Slash48() {
        assertThat(ClientAddress.truncate("203.0.113.77")).isEqualTo("203.0.113.0/24");
        assertThat(ClientAddress.truncate("2001:db8:abcd:1234::5")).isEqualTo("2001:0db8:abcd::/48");
        assertThat(ClientAddress.truncate("not an address")).isEqualTo("unknown");
    }
}
