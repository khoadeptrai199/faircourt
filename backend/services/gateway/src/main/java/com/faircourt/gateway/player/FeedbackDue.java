package com.faircourt.gateway.player;

import java.util.UUID;

/**
 * The caller's own last finished match that is still unanswered (Match-fit feedback design 3.2). Same three keys as the
 * {@code lastFinishedMatch} playmatch-service answers, so one record serves both. The match is the caller's own: it
 * names no other player.
 */
public record FeedbackDue(UUID matchId, int matchNo, int courtNo) {}
