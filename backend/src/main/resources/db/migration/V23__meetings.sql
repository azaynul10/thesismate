-- V23 (F18): meeting slots published by supervisors, bookings by groups, minutes and follow-up actions.
CREATE TABLE meeting_slot (
    id             BIGSERIAL PRIMARY KEY,
    supervisor_id  BIGINT       NOT NULL REFERENCES app_user(id),
    starts_at      TIMESTAMP    NOT NULL,
    ends_at        TIMESTAMP    NOT NULL,
    location       VARCHAR(300) NOT NULL CHECK (length(trim(location)) > 0),
    status         VARCHAR(20)  NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'WITHDRAWN')),
    created_at     TIMESTAMP    NOT NULL DEFAULT NOW(),
    version        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_meeting_slot_times CHECK (ends_at > starts_at)
);
CREATE INDEX idx_meeting_slot_supervisor ON meeting_slot (supervisor_id, status, starts_at);

CREATE TABLE meeting (
    id             BIGSERIAL PRIMARY KEY,
    slot_id        BIGINT      NOT NULL REFERENCES meeting_slot(id),
    group_id       BIGINT      NOT NULL REFERENCES student_group(id) ON DELETE CASCADE,
    agenda         TEXT        NOT NULL CHECK (length(trim(agenda)) > 0),
    status         VARCHAR(20) NOT NULL DEFAULT 'BOOKED' CHECK (status IN ('BOOKED', 'CANCELLED', 'COMPLETED')),
    booked_by      BIGINT      NOT NULL REFERENCES app_user(id),
    booked_at      TIMESTAMP   NOT NULL DEFAULT NOW(),
    cancelled_by   BIGINT      REFERENCES app_user(id),
    cancelled_at   TIMESTAMP,
    cancel_reason  VARCHAR(500),
    minutes        TEXT,
    minutes_by     BIGINT      REFERENCES app_user(id),
    minutes_at     TIMESTAMP,
    version        BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT ck_meeting_minutes CHECK (status <> 'COMPLETED' OR minutes IS NOT NULL),
    CONSTRAINT ck_meeting_cancel  CHECK (status <> 'CANCELLED' OR cancel_reason IS NOT NULL)
);
-- The last line of defence against double booking: one live meeting per slot. Cancelled ones free the slot.
CREATE UNIQUE INDEX uq_meeting_live_slot ON meeting (slot_id) WHERE status <> 'CANCELLED';
CREATE INDEX idx_meeting_group ON meeting (group_id, status);

-- Follow-up actions of the minutes. Each one also becomes an F16 task (source MEETING_ACTION).
CREATE TABLE meeting_action (
    id           BIGSERIAL PRIMARY KEY,
    meeting_id   BIGINT       NOT NULL REFERENCES meeting(id) ON DELETE CASCADE,
    description  VARCHAR(200) NOT NULL CHECK (length(trim(description)) > 0),
    assignee_id  BIGINT       REFERENCES app_user(id),
    due_date     DATE
);
CREATE INDEX idx_meeting_action_meeting ON meeting_action (meeting_id);
