package com.faircourt.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.faircourt.auth.passwordreset.PasswordRules;
import com.faircourt.common.web.ApiException;
import org.junit.jupiter.api.Test;

class PasswordRulesTest {

    private static final String EMAIL = "host@faircourt.local";

    @Test
    void fifteenCharactersAreAcceptedAndFourteenAreRefused() {
        PasswordRules.validate(EMAIL, "fifteen chars!!");
        PasswordRules.validate(EMAIL, "correct horse battery");
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "fourteen chars"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "abcdefghijk1")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "")).isInstanceOf(ApiException.class);
    }

    @Test
    void moreThanSeventyTwoBytesIsRefusedNotCut() {
        PasswordRules.validate(EMAIL, "a1".repeat(36)); // exactly 72 bytes
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "a".repeat(73))).isInstanceOf(ApiException.class);
        // 37 two-byte characters = 74 bytes although only 37 characters
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "é".repeat(37))).isInstanceOf(ApiException.class);
    }

    @Test
    void lengthIsCountedInCodePointsSoAnEmojiIsOneCharacter() {
        // 14 emoji are 28 UTF-16 units but only 14 characters
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "🏸".repeat(14))).isInstanceOf(ApiException.class);
        // 14 emoji + one letter = 15 characters, 57 bytes
        PasswordRules.validate(EMAIL, "🏸".repeat(14) + "a");
        // 18 emoji + "ab" = 74 bytes, over the 72-byte cap
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "🏸".repeat(18) + "ab"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void theEmailAndCommonPasswordsAreRefusedIgnoringCase() {
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "HOST@faircourt.LOCAL"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "PassWordPassWord"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "FairCourtDemo!1"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void oneRepeatedCharacterIsRefused() {
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "z".repeat(20))).isInstanceOf(ApiException.class);
    }

    @Test
    void theErrorSaysNothingAboutWhichRuleFailed() {
        assertThatThrownBy(() -> PasswordRules.validate(EMAIL, "short"))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.getMessage()).isEqualTo("The request is invalid."));
    }
}
