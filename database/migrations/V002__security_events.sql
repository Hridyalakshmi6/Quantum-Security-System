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
