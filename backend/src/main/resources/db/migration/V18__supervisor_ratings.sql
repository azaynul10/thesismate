-- V18 (F4): verified supervisor ratings. One rating per student per completed supervision (allocation).
CREATE TABLE supervisor_rating (
    id            BIGSERIAL PRIMARY KEY,
    allocation_id BIGINT    NOT NULL REFERENCES allocation(id) ON DELETE CASCADE,
    supervisor_id BIGINT    NOT NULL REFERENCES app_user(id),
    student_id    BIGINT    NOT NULL REFERENCES app_user(id),
    score         INT       NOT NULL CHECK (score BETWEEN 1 AND 5),
    comment       TEXT,
    hidden        BOOLEAN   NOT NULL DEFAULT FALSE,
    hidden_reason TEXT,
    hidden_by     BIGINT    REFERENCES app_user(id),
    hidden_at     TIMESTAMP,
    created_at    TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (allocation_id, student_id)
);

CREATE INDEX idx_rating_supervisor ON supervisor_rating (supervisor_id, hidden);
