package com.faircourt.playmatch.game;

import com.faircourt.common.audit.AuditLog;
import com.faircourt.common.identity.CallerIdentity;
import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import com.faircourt.playmatch.access.AccessPolicy;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code PATCH /api/v1/host/games/{gameId}/listing}: this game's host turns "Show in Discovery" on or off (Game list
 * design 3.4). Identity comes only from the gateway's identity token; the path id names the target, never the caller.
 */
@RestController
public class HostGameListingController {

    private final GameListingService service;
    private final AccessPolicy policy;

    public HostGameListingController(GameListingService service, AccessPolicy policy) {
        this.service = service;
        this.policy = policy;
    }

    @PatchMapping(value = "/api/v1/host/games/{gameId}/listing", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<HostListingResponse> set(
            @PathVariable String gameId, CallerIdentity caller, @Valid @RequestBody SetListingRequest request) {
        CallerIdentity.Account account = policy.requireAccount(caller);
        UUID id = parse(gameId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(AuditLog.around(
                        AuditLog.Action.GAME_LISTING_SET,
                        account.userId(),
                        id,
                        null,
                        () -> service.setListed(caller, id, request.listed())));
    }

    /** A malformed id is 404, like an unknown one. */
    private static UUID parse(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
    }
}
