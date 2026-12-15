package com.faircourt.auth.signup;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Email rule for a new account (Public signup design D-8): after trimming 3 to 254 characters, exactly one {@code @},
 * a non-empty part on each side, a dot inside the domain part (not first, not last), no whitespace and no control
 * characters (so a line break can never reach a mail header). The email is stored lower case; only its SHA-256 is kept
 * for people who have no account (D-2).
 */
public final class EmailRules {

    private EmailRules() {}

    /** The trimmed lower-case email, or {@code VALIDATION_FAILED} when it breaks the rule. */
    public static String normalize(String email) {
        String value = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        if (!isValid(value)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        return value;
    }

    static boolean isValid(String value) {
        if (value.length() < 3 || value.length() > 254) {
            return false;
        }
        if (value.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) {
            return false;
        }
        int at = value.indexOf('@');
        if (at < 1 || at != value.lastIndexOf('@') || at == value.length() - 1) {
            return false;
        }
        String domain = value.substring(at + 1);
        return domain.indexOf('.') > 0 && !domain.startsWith(".") && !domain.endsWith(".");
    }

    /** SHA-256 of the (already normalized) email as 64 lower-case hex characters. */
    public static String sha256Hex(String normalizedEmail) {
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256").digest(normalizedEmail.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
