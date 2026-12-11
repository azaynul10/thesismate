-- V17 (F13): approval decision log and the supervisor's final defense list.
CREATE TABLE report_decision (
    id           BIGSERIAL PRIMARY KEY,
    report_id    BIGINT        NOT NULL REFERENCES report(id) ON DELETE CASCADE,
    version_id   BIGINT        REFERENCES report_version(id) ON DELETE CASCADE,
    from_status  VARCHAR(30)   NOT NULL,
    to_status    VARCHAR(30)   NOT NULL,
    decided_by   BIGINT        NOT NULL REFERENCES app_user(id),
    reason       VARCHAR(1000) NOT NULL CHECK (length(trim(reason)) > 0),
    decided_at   TIMESTAMP     NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_report_decision_report ON report_decision (report_id);

CREATE TABLE defense_approval (
    id             BIGSERIAL PRIMARY KEY,
    group_id       BIGINT    NOT NULL REFERENCES student_group(id) ON DELETE CASCADE,
    supervisor_id  BIGINT    NOT NULL REFERENCES app_user(id),
    submitted_at   TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (group_id, supervisor_id)
);
