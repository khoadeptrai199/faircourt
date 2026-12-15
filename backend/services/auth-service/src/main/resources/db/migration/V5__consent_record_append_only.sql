-- auth-service V5 (schema "auth"): consent records become append-only for the application role (Public signup
-- review round 1, owner decision 2026-12-15). A consent record is the proof of what an account accepted and when, so the
-- running service may add and read rows but never change or remove them. Flyway runs as the table owner
-- (fc_auth_migrate), which is allowed to revoke. The role script postgres/init/02-service-roles.sh repeats the revoke,
-- because it re-grants SELECT, INSERT, UPDATE, DELETE on all tables each time it runs.
-- V1 to V4 are already applied and stay untouched.

DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'fc_auth_app') THEN
    REVOKE UPDATE, DELETE ON consent_record FROM fc_auth_app;
  END IF;
END
$$;
