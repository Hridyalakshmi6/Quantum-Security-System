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
