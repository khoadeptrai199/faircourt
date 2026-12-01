package com.faircourt.rating.feedback;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal routes called only by the gateway (AD-15; Match-fit feedback design section 3.3): {@code POST
 * /internal/v1/games/{gameId}/feedback} and {@code GET /internal/v1/feedback/answered?matchId=&attendanceId=}.
 */
@RestController
public class FeedbackController {

    private final FeedbackService service;
    private final FeedbackQuery query;

    public FeedbackController(FeedbackService service, FeedbackQuery query) {
        this.service = service;
        this.query = query;
    }

    @PostMapping(value = "/internal/v1/games/{gameId}/feedback", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<FeedbackResponse> give(
            @PathVariable String gameId, @Valid @RequestBody GiveFeedbackRequest request) {
        UUID game = gameId(gameId);
        if ((request.userId() == null) == (request.attendanceId() == null)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        FeedbackResponse body = service.give(game, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(body);
    }

    @GetMapping("/internal/v1/feedback/answered")
    public ResponseEntity<FeedbackAnsweredResponse> answered(
            @RequestParam String matchId, @RequestParam String attendanceId) {
        boolean answered = query.answered(uuidParam(matchId), uuidParam(attendanceId));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new FeedbackAnsweredResponse(answered));
    }

    /** An unknown or malformed game id is 404, like an unknown game. */
    private static UUID gameId(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
    }

    private static UUID uuidParam(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
    }
}
