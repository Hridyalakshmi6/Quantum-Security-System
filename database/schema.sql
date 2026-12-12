-- =====================================================================================
-- Consolidated database schema for the Quantum-Security-System.
--
-- GENERATED FROM the ordered migrations in database/migrations (V001..V008).
-- This file must stay in sync: whenever a migration is added or changed, regenerate or
-- update this file so that applying schema.sql is equivalent to applying V001..V008 in
-- order. Do not edit the migration blocks below by hand in isolation from the migrations.
--
-- Seed data (roles, permissions, role_permissions) is included because it is part of the
-- migration history.
-- =====================================================================================


-- ===== V001__identity_rbac.sql =====
-- V001: identity, RBAC, sessions, audit. Runs in one transaction: all or nothing.
BEGIN;

CREATE TABLE roles (
    id          SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(32) NOT NULL UNIQUE CHECK (name ~ '^[A-Z_]+$'),
    description TEXT NOT NULL
);

CREATE TABLE permissions (
    id          SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(64) NOT NULL UNIQUE CHECK (name ~ '^[A-Z_]+$'),
    description TEXT NOT NULL
);

CREATE TABLE users (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username           VARCHAR(64)  NOT NULL CHECK (username ~ '^[A-Za-z0-9_-]{3,64}$'),
    email              VARCHAR(254) NOT NULL,
    password_hash      VARCHAR(255) NOT NULL,
    status             VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE'
                       CHECK (status IN ('ACTIVE', 'LOCKED', 'DISABLED')),
    failed_login_count INTEGER      NOT NULL DEFAULT 0 CHECK (failed_login_count >= 0),
    locked_until       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX users_username_lower_uq ON users (lower(username));
CREATE UNIQUE INDEX users_email_lower_uq    ON users (lower(email));

CREATE TABLE user_roles (
    user_id    BIGINT   NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id    SMALLINT NOT NULL REFERENCES roles(id),
    granted_by BIGINT   REFERENCES users(id) ON DELETE SET NULL,
    granted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE role_permissions (
    role_id       SMALLINT NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_id SMALLINT NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE sessions (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash         CHAR(64)    NOT NULL UNIQUE,   -- SHA-256 hex of the token, never the token
    status             VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
                       CHECK (status IN ('ACTIVE', 'RESTRICTED', 'REVOKED', 'EXPIRED')),
    restriction_reason TEXT,
    ip_address         INET,
    user_agent         TEXT,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at         TIMESTAMPTZ NOT NULL,
    revoked_at         TIMESTAMPTZ,
    CHECK (expires_at > created_at)
);
CREATE INDEX sessions_user_status_idx ON sessions (user_id, status);

CREATE TABLE audit_logs (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor_user_id BIGINT REFERENCES users(id),        -- no cascade: users are disabled, not deleted
    action        VARCHAR(64) NOT NULL,
    target_type   VARCHAR(32),
    target_id     VARCHAR(64),
    details       JSONB       NOT NULL DEFAULT '{}'::jsonb,
    ip_address    INET,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX audit_logs_created_idx ON audit_logs (created_at DESC);

CREATE FUNCTION audit_logs_immutable() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER audit_logs_no_change
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION audit_logs_immutable();

-- Seed data (initial design; refined in Phase 4)
INSERT INTO roles (name, description) VALUES
    ('ADMIN',    'Full administrative access'),
    ('EMPLOYEE', 'Standard user of the shared environment'),
    ('GUEST',    'Read-only restricted access');

INSERT INTO permissions (name, description) VALUES
    ('DASHBOARD_VIEW',    'View the administrator dashboard'),
    ('USER_READ',         'List and view user accounts'),
    ('USER_MANAGE',       'Create, disable and edit user accounts'),
    ('ROLE_ASSIGN',       'Assign or remove roles'),
    ('PERMISSION_MANAGE', 'Change which permissions a role has'),
    ('RESOURCE_READ',     'Read shared resources'),
    ('RESOURCE_WRITE',    'Modify shared resources'),
    ('AUDIT_READ',        'View audit logs'),
    ('ALERT_MANAGE',      'View and handle security alerts'),
    ('ACCOUNT_RESTORE',   'Approve restoration of locked accounts');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p WHERE r.name = 'ADMIN';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p
  ON p.name IN ('RESOURCE_READ', 'RESOURCE_WRITE') WHERE r.name = 'EMPLOYEE';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p
  ON p.name = 'RESOURCE_READ' WHERE r.name = 'GUEST';

COMMIT;


-- ===== V002__security_events.sql =====
BEGIN;

CREATE TABLE security_events (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       BIGINT REFERENCES users(id),                 -- no cascade: users are disabled, not deleted
    session_id    UUID REFERENCES sessions(id) ON DELETE SET NULL,
    event_type    VARCHAR(48) NOT NULL,
    source_module VARCHAR(16) NOT NULL
                  CHECK (source_module IN ('AUTH_ML', 'RBAC', 'HOST_IDS', 'NETWORK_IDS')),
    severity      VARCHAR(8)  NOT NULL CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    risk_score    SMALLINT    NOT NULL CHECK (risk_score BETWEEN 0 AND 100),
    description   TEXT        NOT NULL,
    status        VARCHAR(16) NOT NULL DEFAULT 'NEW'
                  CHECK (status IN ('NEW', 'ACKNOWLEDGED', 'RESOLVED')),
    details       JSONB       NOT NULL DEFAULT '{}'::jsonb,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX security_events_user_time_idx ON security_events (user_id, created_at DESC);
CREATE INDEX security_events_created_idx   ON security_events (created_at DESC);

COMMIT;


-- ===== V003__rename_role_assign_permission.sql =====
UPDATE permissions SET name = 'ASSIGN_ROLES' WHERE name = 'ROLE_ASSIGN';


-- ===== V004__alerts.sql =====
BEGIN;

CREATE TABLE alerts (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    BIGINT      NOT NULL REFERENCES users(id),
    session_id UUID        REFERENCES sessions(id) ON DELETE SET NULL,
    level      VARCHAR(16) NOT NULL CHECK (level IN ('WARNING', 'REAUTHENTICATE', 'RESTRICT')),
    risk_score NUMERIC(5,2) NOT NULL CHECK (risk_score BETWEEN 0 AND 100),
    message    TEXT        NOT NULL,
    status     VARCHAR(16) NOT NULL DEFAULT 'NEW' CHECK (status IN ('NEW', 'ACKNOWLEDGED', 'RESOLVED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX alerts_user_time_idx ON alerts (user_id, created_at DESC);

COMMIT;


-- ===== V005__user_status_restricted.sql =====
BEGIN;

DO $$
DECLARE c text;
BEGIN
    SELECT conname INTO c FROM pg_constraint
    WHERE conrelid = 'users'::regclass AND contype = 'c' AND pg_get_constraintdef(oid) LIKE '%LOCKED%';
    IF c IS NOT NULL THEN
        EXECUTE format('ALTER TABLE users DROP CONSTRAINT %I', c);
    END IF;
END $$;

ALTER TABLE users ADD CONSTRAINT users_status_check
    CHECK (status IN ('ACTIVE', 'LOCKED', 'DISABLED', 'RESTRICTED'));

COMMIT;


-- ===== V006__authentication_logs.sql =====
BEGIN;

CREATE TABLE authentication_logs (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT        NOT NULL REFERENCES users(id),
    session_id UUID          REFERENCES sessions(id) ON DELETE SET NULL,
    score      NUMERIC(10,6) NOT NULL,
    threshold  NUMERIC(10,6) NOT NULL,
    matched    BOOLEAN       NOT NULL,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX authentication_logs_user_idx ON authentication_logs (user_id, id DESC);

COMMIT;


-- ===== V007__host_events.sql =====
BEGIN;

INSERT INTO permissions (name, description)
VALUES ('HOST_EVENT_INGEST', 'Submit host activity windows for intrusion scoring');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name = 'HOST_EVENT_INGEST'
WHERE r.name = 'ADMIN';

CREATE TABLE host_events (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT        NOT NULL REFERENCES users(id),
    features   JSONB         NOT NULL,
    score      NUMERIC(10,6) NOT NULL,
    threshold  NUMERIC(10,6) NOT NULL,
    flagged    BOOLEAN       NOT NULL,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now()
);

COMMIT;


-- ===== V008__enrolment.sql =====
-- V008: real browser enrolment (Task 2.9). Only timing numbers are stored, never text.
BEGIN;

CREATE TABLE enrolment_samples (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    features   JSONB       NOT NULL,   -- the 21 timing values, in model feature order
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (jsonb_typeof(features) = 'array')
);
CREATE INDEX enrolment_samples_user_idx ON enrolment_samples (user_id, id);

-- One row per user that has started or finished enrolling.
CREATE TABLE behaviour_model_status (
    user_id        BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    status         VARCHAR(24) NOT NULL DEFAULT 'PENDING'
                   CHECK (status IN ('PENDING', 'INSUFFICIENT_IMPOSTORS', 'ACTIVE')),
    sample_count   INTEGER     NOT NULL DEFAULT 0 CHECK (sample_count >= 0),
    impostor_users INTEGER     NOT NULL DEFAULT 0 CHECK (impostor_users >= 0),
    threshold      NUMERIC(10,6),
    model_source   TEXT,
    trained_at     TIMESTAMPTZ,
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

COMMIT;
