CREATE TABLE supervision_change_request (
    id                          BIGSERIAL PRIMARY KEY,
    group_id                    BIGINT      NOT NULL REFERENCES student_group(id) ON DELETE CASCADE,
    allocation_id               BIGINT      NOT NULL REFERENCES allocation(id),
    new_supervisor_id           BIGINT      NOT NULL REFERENCES app_user(id),
    supervisor_role             VARCHAR(20) NOT NULL CHECK (supervisor_role IN ('SUPERVISOR', 'CO_SUPERVISOR')),
    reason                      TEXT        NOT NULL,
    status                      VARCHAR(30) NOT NULL DEFAULT 'PENDING_SUPERVISOR'
                                CHECK (status IN ('PENDING_SUPERVISOR', 'PENDING_COORDINATOR', 'APPROVED',
                                                  'REJECTED_BY_SUPERVISOR', 'REJECTED_BY_COORDINATOR', 'WITHDRAWN')),
    supervisor_response_reason  TEXT,
    coordinator_decision_reason TEXT,
    requested_by                BIGINT      NOT NULL REFERENCES app_user(id),
    decided_by                  BIGINT      REFERENCES app_user(id),
    created_at                  TIMESTAMP   NOT NULL DEFAULT NOW(),
    supervisor_responded_at     TIMESTAMP,
    closed_at                   TIMESTAMP
);

-- An allocation can have only one open change request at a time.
CREATE UNIQUE INDEX uq_open_change_per_allocation ON supervision_change_request (allocation_id)
    WHERE status IN ('PENDING_SUPERVISOR', 'PENDING_COORDINATOR');
CREATE INDEX idx_change_group ON supervision_change_request (group_id, status);
CREATE INDEX idx_change_new_supervisor ON supervision_change_request (new_supervisor_id, status);
CREATE INDEX idx_change_status ON supervision_change_request (status);

-- A transferred allocation comes from a change request instead of a supervision request.
ALTER TABLE allocation ALTER COLUMN request_id DROP NOT NULL;
ALTER TABLE allocation ADD COLUMN change_request_id BIGINT UNIQUE REFERENCES supervision_change_request(id);
ALTER TABLE allocation ADD CONSTRAINT chk_allocation_source CHECK (
    (request_id IS NOT NULL AND change_request_id IS NULL)
    OR (request_id IS NULL AND change_request_id IS NOT NULL));