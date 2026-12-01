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