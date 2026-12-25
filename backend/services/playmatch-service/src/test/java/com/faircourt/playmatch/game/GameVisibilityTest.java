package com.faircourt.playmatch.game;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.identity.CallerIdentity;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GameVisibilityTest {

    @Test
    void anAnonymousCallerIsShownEveryoneGamesOnly() {
        assertThat(GameVisibility.shownTo(new CallerIdentity.Anonymous())).containsExactly(GameVisibility.EVERYONE);
    }

    @Test
    void anAccountIsShownEveryoneAndSignedInGamesAndNeverLinkOnly() {
        assertThat(GameVisibility.shownTo(new CallerIdentity.Account(UUID.randomUUID())))
                .containsExactlyInAnyOrder(GameVisibility.EVERYONE, GameVisibility.SIGNED_IN)
                .doesNotContain(GameVisibility.LINK_ONLY);
    }

    @Test
    void onlyLinkOnlyNeedsNoVenue() {
        assertThat(GameVisibility.LINK_ONLY.needsVenue()).isFalse();
        assertThat(GameVisibility.SIGNED_IN.needsVenue()).isTrue();
        assertThat(GameVisibility.EVERYONE.needsVenue()).isTrue();
    }
}
