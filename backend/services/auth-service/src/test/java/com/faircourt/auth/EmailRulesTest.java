package com.faircourt.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.faircourt.auth.signup.EmailRules;
import com.faircourt.common.web.ApiException;
import org.junit.jupiter.api.Test;

/** TC-51: the email rule of a new account (Public signup design D-8). */
class EmailRulesTest {

    @Test
    void validEmailsAreTrimmedAndLowerCased() {
        assertThat(EmailRules.normalize("a@b.co")).isEqualTo("a@b.co");
        assertThat(EmailRules.normalize("  Lan.Nguyen+x@Mail.Example.vn ")).isEqualTo("lan.nguyen+x@mail.example.vn");
    }

    @Test
    void brokenEmailsAreRefused() {
        String[] bad = {
            "a@b.co\r\nBcc: x@y.z",
            "no-at-sign",
            "a@b",
            "a b@c.de",
            "a".repeat(250) + "@b.co",
            "@b.co",
            "a@.co",
            "a@b.",
            "a@@b.co",
            "a@b@c.de",
            "a\u0007@b.co",
            "",
            "   "
        };
        for (String email : bad) {
            assertThatThrownBy(() -> EmailRules.normalize(email)).as(email).isInstanceOf(ApiException.class);
        }
        assertThatThrownBy(() -> EmailRules.normalize(null)).isInstanceOf(ApiException.class);
    }

    @Test
    void sha256HexMatchesAKnownDigest() {
        // SHA-256 of "abc" (FIPS 180-2 test vector).
        assertThat(EmailRules.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
