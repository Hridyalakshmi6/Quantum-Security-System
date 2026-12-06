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
