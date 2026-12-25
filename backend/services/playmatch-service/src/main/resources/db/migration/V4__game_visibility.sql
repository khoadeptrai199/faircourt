-- playmatch-service V4: three visibility levels per game (Game visibility design section 4; OD-33 a, OD-35 a, OD-47 a).
-- Replaces the boolean "listed" (Game list, V3). Every game listed today becomes "Signed-in players" (SIGNED_IN);
-- every other game is "Link only" (LINK_ONLY). The owner consented on 2026-12-22 to dropping the old column and its
-- index after the copy. V1 to V3 are untouched.

ALTER TABLE game
  ADD COLUMN visibility VARCHAR(16) NOT NULL DEFAULT 'LINK_ONLY',
  ADD CONSTRAINT ck_game_visibility CHECK (visibility IN ('LINK_ONLY', 'SIGNED_IN', 'EVERYONE'));

UPDATE game SET visibility = 'SIGNED_IN' WHERE listed;

ALTER TABLE game
  DROP CONSTRAINT ck_game_listed_needs_venue,
  ADD CONSTRAINT ck_game_visible_needs_venue CHECK (visibility = 'LINK_ONLY' OR venue_id IS NOT NULL);

DROP INDEX ix_game_listed;

-- The public list reads only games shown in Find a game, by state and start time.
CREATE INDEX ix_game_visible ON game (state, starts_at) WHERE visibility <> 'LINK_ONLY';

ALTER TABLE game DROP COLUMN listed;
