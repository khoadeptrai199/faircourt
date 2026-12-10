package com.faircourt.gateway.routing;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UrlPathHelper;

/**
 * The path of a request as the rest of the gateway sees it: percent-decoded, without path parameters ({@code ;x=1}),
 * with repeated slashes and {@code .} / {@code ..} segments resolved, and without a trailing slash. Filters that pick
 * a rule by path (rate-limit group, body limit) must use this, not the raw {@code getRequestURI()}, otherwise a
 * spelling such as {@code /api/v1/auth/%6Cogin} or {@code /api/v1/auth/login/} could escape the rule while still
 * reaching the same handler.
 */
public final class RequestPath {

    private static final UrlPathHelper HELPER = UrlPathHelper.defaultInstance;

    private RequestPath() {}

    public static String of(HttpServletRequest request) {
        String path =
                StringUtils.cleanPath(HELPER.getPathWithinApplication(request).replaceAll("/{2,}", "/"));
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }
}
