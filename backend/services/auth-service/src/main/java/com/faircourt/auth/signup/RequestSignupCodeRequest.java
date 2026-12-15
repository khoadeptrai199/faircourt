package com.faircourt.auth.signup;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/auth/signup/code}. The email rule itself is {@link EmailRules}. */
public record RequestSignupCodeRequest(
        @NotBlank @Size(max = 300) String email) {}
