package com.faircourt.auth.signup;

import com.faircourt.common.web.ApiError;
import com.faircourt.common.web.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * While the signup switch is off, both signup routes answer 404 before any work: before the body is read, validated
 * or its content type checked (Public signup design 3.2 and 5.4). The service-level check stays as a second gate.
 */
@Component
public class SignupSwitchFilter extends OncePerRequestFilter {

    private static final Set<String> PATHS = Set.of("/api/v1/auth/signup/code", "/api/v1/auth/signup");

    private final SignupProperties properties;

    public SignupSwitchFilter(SignupProperties properties) {
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return properties.enabled() || !PATHS.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        ErrorCode code = ErrorCode.NOT_FOUND;
        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(ApiError.of(code, code.defaultMessage()).toJson());
    }
}
