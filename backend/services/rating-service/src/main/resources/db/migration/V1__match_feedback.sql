-- rating-service V1: one private match-fit answer per player per match (blueprint sections 4, 12, 13).
-- Same columns as section 12 minus the foreign key to match_player: that table belongs to playmatch-service (AD-12),
-- so "this player was in that finished match" is checked by calling playmatch-service before the insert.
-- fit is VARCHAR(11), not the blueprint's VARCHAR(10): 'ABOUT_RIGHT' has 11 characters (design D-5).
CREATE TABLE match_feedback (
  match_id UUID NOT NULL,
  attendance_id UUID NOT NULL,
  fit VARCHAR(11) NOT NULL CHECK (fit IN ('TOO_EASY','ABOUT_RIGHT','TOO_HARD')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (match_id, attendance_id)
);
