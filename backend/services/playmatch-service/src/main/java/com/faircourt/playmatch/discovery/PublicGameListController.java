package com.faircourt.playmatch.discovery;

import com.faircourt.common.identity.CallerIdentity;
import com.faircourt.playmatch.game.GameVisibility;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /api/v1/public/games}: anyone; the shown, open games that have not ended (Game list design 3.1, Game
 * visibility design 3.1). The caller kind chooses the levels: no identity token means anonymous. The {@code area}
 * parameter is read from the raw request so a comma inside a value is never split.
 */
@RestController
public class PublicGameListController {

    private final ListedGameQuery query;
    private final Clock clock;

    public PublicGameListController(ListedGameQuery query, Clock clock) {
        this.query = query;
        this.clock = clock;
    }

    @GetMapping("/api/v1/public/games")
    public PublicGameListResponse list(HttpServletRequest request, CallerIdentity caller) {
        DiscoveryFilter filter = DiscoveryFilter.parse(
                request.getParameter("date"),
                request.getParameter("from"),
                request.getParameterValues("area"),
                request.getParameter("format"),
                request.getParameter("maxPriceVnd"),
                clock);
        return query.find(filter, GameVisibility.shownTo(caller));
    }
}
