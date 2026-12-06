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
