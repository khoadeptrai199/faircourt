package com.faircourt.auth.signup;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Public signup switch (Public signup design 5.4, D-9). Off by default; on only in the {@code local} profile. While it
 * is off, both signup routes answer 404 before any work is done.
 *
 * @param enabled whether signup is open (null counts as false)
 */
@ConfigurationProperties("faircourt.signup")
public record SignupProperties(Boolean enabled) {

    public SignupProperties {
        if (enabled == null) {
            enabled = false;
        }
    }
}
