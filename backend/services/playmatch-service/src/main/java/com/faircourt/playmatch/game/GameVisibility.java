package com.faircourt.playmatch.game;

import com.faircourt.common.identity.CallerIdentity;
import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.EnumSet;
import java.util.Set;

/**
 * Who can find a game in Find a game (Game visibility design section 5). Constants equal the {@code game.visibility}
 * {@code CHECK} values. There is no transition check: while a game is open the host may move it to any level. The link
 * and guest check-in work at every level.
 */
public enum GameVisibility {
    /** Not shown in Find a game. */
    LINK_ONLY,
    /** Shown in Find a game to signed-in accounts. */
    SIGNED_IN,
    /** Shown in Find a game to everyone. */
    EVERYONE;

    /**
     * Levels listed for this caller: anonymous (a guest cookie is not an account, OD-48) sees {@code EVERYONE}; an
     * account also sees {@code SIGNED_IN}. {@code LINK_ONLY} is never listed.
     */
    public static Set<GameVisibility> shownTo(CallerIdentity caller) {
        return caller instanceof CallerIdentity.Account ? EnumSet.of(EVERYONE, SIGNED_IN) : EnumSet.of(EVERYONE);
    }

    /**
     * Reads a level from JSON by name only. Without this, Jackson would also accept a number as the position of a
     * constant ({@code "visibility": 1} would mean {@code SIGNED_IN}); an unknown name or a number is a 400.
     */
    @JsonCreator
    public static GameVisibility fromJson(String name) {
        return valueOf(name);
    }

    /** True for the levels that need an active venue from the list. */
    public boolean needsVenue() {
        return this != LINK_ONLY;
    }
}
