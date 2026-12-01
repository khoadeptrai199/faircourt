package com.faircourt.gateway.player;

/**
 * Body of {@code POST /api/v1/games/{gameId}/me/feedback} (blueprint section 13): the match and the answer. Both are
 * validated in the controller. Any other key in the browser body (a user or attendance id) is ignored.
 */
public record GiveFeedbackRequest(String matchId, String fit) {}
