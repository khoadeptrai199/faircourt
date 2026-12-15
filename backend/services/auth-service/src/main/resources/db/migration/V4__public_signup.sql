-- auth-service V4 (schema "auth"): public signup (Public signup feature, design approved 2026-12-15).
--   * signup_request: one row per code request for an email. The email itself is not stored, only its SHA-256 (design D-2);
--     rows older than 24 hours are deleted at each code request. code_hash is NULL when the email already had an account.
--   * consent_record: the consent a new account accepted, one row per purpose and text version (design 5.5).
-- V1, V2 and V3 are already applied and stay untouched.

CREATE TABLE signup_request (
  id UUID PRIMARY KEY,
  email_hash CHAR(64) NOT NULL,
  code_hash VARCHAR(100),
  planned_user_id UUID,
  created_at TIMESTAMPTZ NOT NULL,
  expires_at TIMESTAMPTZ NOT NULL,
  failed_attempts SMALLINT NOT NULL DEFAULT 0 CHECK (failed_attempts >= 0),
  consumed_at TIMESTAMPTZ,
  CHECK (expires_at > created_at)
);
CREATE INDEX ix_signup_request_email_created ON signup_request (email_hash, created_at DESC);
CREATE INDEX ix_signup_request_created ON signup_request (created_at);

CREATE TABLE consent_record (
  id UUID PRIMARY KEY,
  user_id UUID NOT NULL REFERENCES app_user(id),
  purpose VARCHAR(20) NOT NULL CHECK (purpose IN ('ACCOUNT', 'PLAY')),
  text_version VARCHAR(40) NOT NULL,
  accepted_at TIMESTAMPTZ NOT NULL,
  UNIQUE (user_id, purpose, text_version)
);
