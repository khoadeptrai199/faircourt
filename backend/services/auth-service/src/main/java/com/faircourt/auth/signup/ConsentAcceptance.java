package com.faircourt.auth.signup;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** One accepted consent in {@code POST /api/v1/auth/signup}: the purpose and the text version the browser showed. */
public record ConsentAcceptance(
        @NotBlank @Size(max = 20) String purpose,
        @NotBlank @Size(max = 40) String textVersion) {}
