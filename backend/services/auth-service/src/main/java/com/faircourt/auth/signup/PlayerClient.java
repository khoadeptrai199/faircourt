package com.faircourt.auth.signup;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.common.web.RequestIdFilter;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * auth-service's only call to player-service: {@code POST /internal/v1/players/members} (Public signup design 3.3,
 * AD-15). Short timeouts (2 s connect, 5 s read, owner decision 2026-11-17); the write is never retried here (the
 * route is idempotent by user id, so the person's own retry is safe). Names are never logged.
 */
@Component
public class PlayerClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

    private final RestClient client;

    PlayerClient(@Value("${faircourt.services.player-url}") String playerUrl) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        factory.setReadTimeout(READ_TIMEOUT);
        this.client =
                RestClient.builder().baseUrl(playerUrl).requestFactory(factory).build();
    }

    private record MemberRequest(UUID userId, String displayName) {}

    /** The member profile player-service holds for the account. */
    public record MemberProfile(UUID playerId, String displayName) {}

    /**
     * Creates the profile of the account-to-be, or returns the one that exists. Connection failure, timeout, 5xx or an
     * unreadable answer: 503. A 4xx cannot happen after auth's own name check: 500.
     */
    public MemberProfile findOrCreateMember(UUID userId, String displayName) {
        try {
            MemberProfile response = client.post()
                    .uri("/internal/v1/players/members")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(RequestIdFilter.HEADER, RequestIdFilter.currentRequestId())
                    .body(new MemberRequest(userId, displayName))
                    .retrieve()
                    .body(MemberProfile.class);
            if (response == null || response.playerId() == null) {
                throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE);
            }
            return response;
        } catch (HttpClientErrorException e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR);
        } catch (RestClientException e) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }
}
