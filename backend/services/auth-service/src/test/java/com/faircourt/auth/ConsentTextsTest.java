package com.faircourt.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.auth.signup.ConsentPurpose;
import com.faircourt.auth.signup.ConsentTexts;
import org.junit.jupiter.api.Test;

/**
 * TC-50 (backend half): pins the consent text versions. The frontend test pins the same pair; a text change needs a new
 * version id on both sides (Public signup design D-7).
 */
class ConsentTextsTest {

    @Test
    void theCurrentVersionsArePinned() {
        assertThat(ConsentTexts.currentVersion(ConsentPurpose.ACCOUNT)).isEqualTo("ACCOUNT-draft-2026-12-15");
        assertThat(ConsentTexts.currentVersion(ConsentPurpose.PLAY)).isEqualTo("PLAY-draft-2026-12-15");
    }
}
