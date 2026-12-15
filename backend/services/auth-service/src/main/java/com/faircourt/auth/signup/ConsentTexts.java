package com.faircourt.auth.signup;

/**
 * The current version id of each consent text (Public signup design 5.5, D-7). The words live in the frontend copy
 * file; the browser sends the version it showed and the server stores it only when it is the current one. A text
 * change needs a new version id here and in {@code copy/en.ts}. The wording is a placeholder until legal readiness.
 */
public final class ConsentTexts {

    public static final String ACCOUNT_VERSION = "ACCOUNT-draft-2026-12-15";
    public static final String PLAY_VERSION = "PLAY-draft-2026-12-15";

    private ConsentTexts() {}

    public static String currentVersion(ConsentPurpose purpose) {
        return switch (purpose) {
            case ACCOUNT -> ACCOUNT_VERSION;
            case PLAY -> PLAY_VERSION;
        };
    }
}
