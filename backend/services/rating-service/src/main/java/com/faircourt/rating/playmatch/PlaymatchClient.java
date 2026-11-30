package com.faircourt.rating.playmatch;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.common.web.RequestIdFilter;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * rating-service's call to playmatch-service: {@code GET
 * /internal/v1/games/{gameId}/matches/{matchId}/participant?userId=|attendanceId=} (AD-15). Short timeouts
 * ({@code faircourt.services}: 2 s connect, 5 s read), no retry. A 404 means "no such participant" and stays 404; any
 * other failure is 503. Ids and answers are never logged.
 */
@Component
public class PlaymatchClient {

    /** What playmatch-service knows about the caller in that match. */
    public record Participant(UUID attendanceId, MatchState matchState) {}

    private final RestClient client;

    PlaymatchClient(
            @Value("${faircourt.services.playmatch-url}") String playmatchUrl,
            @Value("${faircourt.services.connect-timeout}") Duration connectTimeout,
            @Value("${faircourt.services.read-timeout}") Duration readTimeout) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(connectTimeout).build());
        factory.setReadTimeout(readTimeout);
        this.client = RestClient.builder()
                .baseUrl(playmatchUrl)
                .requestFactory(factory)
                .build();
    }

    /** Exactly one of {@code userId} and {@code attendanceId} is given by the caller of this method. */
    public Participant participant(UUID gameId, UUID matchId, UUID userId, UUID attendanceId) {
        try {
            Participant answer = client.get()
                    .uri(builder -> {
                        builder.path("/internal/v1/games/{gameId}/matches/{matchId}/participant");
                        if (userId != null) {
                            builder.queryParam("userId", userId);
                        } else {
                            builder.queryParam("attendanceId", attendanceId);
                        }
                        return builder.build(gameId, matchId);
                    })
                    .header(RequestIdFilter.HEADER, RequestIdFilter.currentRequestId())
                    .retrieve()
                    .body(Participant.class);
            if (answer == null || answer.attendanceId() == null || answer.matchState() == null) {
                throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE);
            }
            return answer;
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
                throw new ApiException(ErrorCode.NOT_FOUND);
            }
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE);
        } catch (RestClientException e) {
            // Includes a body that cannot be read (also an unknown match state): 503, never 500.
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }
}
