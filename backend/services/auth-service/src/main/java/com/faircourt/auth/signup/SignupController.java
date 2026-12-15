package com.faircourt.auth.signup;

import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public signup, two anonymous steps (Public signup design 3; owner approved 2026-12-15). The gateway forwards both
 * routes here without an identity. Nothing in any answer says whether an email has an account.
 */
@RestController
public class SignupController {

    private final SignupService service;

    public SignupController(SignupService service) {
        this.service = service;
    }

    /** Always 202 with an empty JSON object, whatever the email is. */
    @PostMapping(value = "/api/v1/auth/signup/code", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> requestCode(@Valid @RequestBody RequestSignupCodeRequest request) {
        service.requestCode(request.email());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .cacheControl(CacheControl.noStore())
                .body(Map.of());
    }

    /** 201 with an empty JSON object; no cookie and no session (the person signs in normally). */
    @PostMapping(value = "/api/v1/auth/signup", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> complete(@Valid @RequestBody CompleteSignupRequest request) {
        service.complete(
                request.email(), request.code(), request.password(), request.displayName(), request.consents());
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(Map.of());
    }
}
