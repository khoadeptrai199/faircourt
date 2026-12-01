package com.faircourt.gateway.player;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.common.web.RequestIdFilter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * The gateway's calls to rating-service (Match-fit feedback design 3.3, AD-15): {@code POST
 * /internal/v1/games/{gameId}/feedback} and {@code GET /internal/v1/feedback/answered}. Short timeouts
 * ({@code spring.http.clients}: 2 s connect, 5 s read) and no retry of a write. The browser's cookie is never forwarded;
 * the gateway names the caller it resolved as an explicit argument. Bodies and answers are never logged.
 */
@Component
public class RatingClient {

    private final RestClient client;

    public RatingClient(RestClient.Builder builder, @Value("${faircourt.services.rating-url}") String ratingUrl) {
        this.client = builder.baseUrl(ratingUrl).build();
    }

    private record Fit(String fit) {}

    private record Answered(Boolean answered) {}

    /**
     * Stores the caller's answer. Exactly one of {@code userId} (a signed-in account) or {@code attendanceId} (a guest
     * the gateway resolved) is given. 404 not a participant, 409 not finished or already answered, 400 bad input, 503 a
     * service is down. Never retried.
     */
    public FeedbackFit give(UUID gameId, UUID userId, UUID attendanceId, UUID matchId, FeedbackFit fit) {
        // Only the one id that exists is sent; a null key would blur "exactly one".
        Map<String, Object> body = new LinkedHashMap<>();
        if (userId != null) {
            body.put("userId", userId);
        } else {
            body.put("attendanceId", attendanceId);
        }
        body.put("matchId", matchId);
        body.put("fit", fit.name());
        try {
            Fit answer = client.post()
                    .uri("/internal/v1/games/{gameId}/feedback", gameId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(RequestIdFilter.HEADER, RequestIdFilter.currentRequestId())
                    .body(body)
                    .retrieve()
                    .body(Fit.class);
            if (answer == null || answer.fit() == null) {
                throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE);
            }
            // Only one of the three known answers is passed on; anything else from rating is a broken answer (503).
            try {
                return FeedbackFit.valueOf(answer.fit());
            } catch (IllegalArgumentException e) {
                throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE);
            }
        } catch (HttpClientErrorException e) {
            throw mapClientError(e);
        } catch (RestClientException e) {
            // Also a body that cannot be read, not only a failed call: 503, never 500.
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }

    /** Whether this attendance already answered this match. Any failure is an {@link ApiException}. */
    public boolean answered(UUID matchId, UUID attendanceId) {
        try {
            Answered answer = client.get()
                    .uri(
                            "/internal/v1/feedback/answered?matchId={matchId}&attendanceId={attendanceId}",
                            matchId,
                            attendanceId)
                    .header(RequestIdFilter.HEADER, RequestIdFilter.currentRequestId())
                    .retrieve()
                    .body(Answered.class);
            if (answer == null || answer.answered() == null) {
                throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE);
            }
            return answer.answered();
        } catch (HttpClientErrorException e) {
            throw mapClientError(e);
        } catch (RestClientException e) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }

    private static ApiException mapClientError(HttpClientErrorException e) {
        HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
        if (status == HttpStatus.BAD_REQUEST) {
            return new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        if (status == HttpStatus.NOT_FOUND) {
            return new ApiException(ErrorCode.NOT_FOUND);
        }
        if (status == HttpStatus.CONFLICT) {
            return new ApiException(ErrorCode.STATE_CONFLICT);
        }
        return new ApiException(ErrorCode.SERVICE_UNAVAILABLE);
    }
}
