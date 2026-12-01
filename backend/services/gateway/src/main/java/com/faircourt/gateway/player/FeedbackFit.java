package com.faircourt.gateway.player;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;

/** The three match-fit answers the browser may send (blueprint section 4); the names equal rating-service's. */
public enum FeedbackFit {
    TOO_EASY,
    ABOUT_RIGHT,
    TOO_HARD;

    /** An unknown, missing or differently cased value is {@code 400 VALIDATION_FAILED}. */
    static FeedbackFit parse(String value) {
        if (value != null) {
            for (FeedbackFit fit : values()) {
                if (fit.name().equals(value)) {
                    return fit;
                }
            }
        }
        throw new ApiException(ErrorCode.VALIDATION_FAILED);
    }
}
