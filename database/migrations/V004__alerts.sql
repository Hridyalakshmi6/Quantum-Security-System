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
