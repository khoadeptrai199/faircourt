-- playmatch-service V3: venue list and "show in Discovery" for games (F22 design section 4, owner 2026-12-01).
-- A venue is a public place with coordinates (the browser computes distance from them). No venue rows are
-- inserted here: the real list comes from the owner in a later migration (OD-27). Existing games stay unlisted
-- and without a venue from the list. V1 and V2 are untouched.

CREATE TABLE venue (
  id UUID PRIMARY KEY,
  name VARCHAR(120) NOT NULL CHECK (length(trim(name)) > 0),
  address VARCHAR(200) NOT NULL,
  area VARCHAR(60) NOT NULL,
  latitude NUMERIC(8,6) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
  longitude NUMERIC(9,6) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
  active BOOLEAN NOT NULL DEFAULT true,
  UNIQUE (name, address)
);

ALTER TABLE game
  ADD COLUMN venue_id UUID NULL REFERENCES venue(id),
  ADD COLUMN listed BOOLEAN NOT NULL DEFAULT false,
  ADD CONSTRAINT ck_game_listed_needs_venue CHECK (NOT listed OR venue_id IS NOT NULL);

-- The public list reads only listed games, by state and start time.
CREATE INDEX ix_game_listed ON game (state, starts_at) WHERE listed;
