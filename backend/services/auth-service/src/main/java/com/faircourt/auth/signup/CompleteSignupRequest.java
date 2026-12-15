package com.faircourt.auth.signup;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Body of {@code POST /api/v1/auth/signup}. The "repeat the password" entry exists only in the form. Password, name
 * and email rules are checked in the service ({@code PasswordRules}, {@link EmailRules}, display name rule).
 */
public record CompleteSignupRequest(
        @NotBlank @Size(max = 300) String email,
        @NotBlank @Pattern(regexp = "\\d{8}") String code,
        @NotEmpty @Size(max = 128) String password,
        @NotNull @Size(max = 400) String displayName,
        @NotNull @Size(max = 10) List<@Valid @NotNull ConsentAcceptance> consents) {}
