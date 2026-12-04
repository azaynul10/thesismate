-- V14 (F21): internship companies, placement applications and the Chairperson's decision log.
CREATE TABLE company (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(200) NOT NULL,
    website     VARCHAR(300),
    address     TEXT,
    industry    VARCHAR(120),
    description TEXT,
    approved    BOOLEAN      NOT NULL DEFAULT FALSE,
    proposed_by BIGINT       REFERENCES app_user(id),
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- Same company cannot be listed twice with different letter case.
CREATE UNIQUE INDEX uq_company_name ON company (LOWER(name));

CREATE TABLE placement_application (
    id                         BIGSERIAL PRIMARY KEY,
    student_id                 BIGINT       NOT NULL REFERENCES app_user(id),
    group_id                   BIGINT       NOT NULL REFERENCES student_group(id),
    company_id                 BIGINT       NOT NULL REFERENCES company(id),
    job_role                   VARCHAR(150) NOT NULL,
    start_date                 DATE         NOT NULL,
    end_date                   DATE         NOT NULL,
    industry_supervisor_name   VARCHAR(150) NOT NULL,
    industry_supervisor_title  VARCHAR(150),
    industry_supervisor_email  VARCHAR(255) NOT NULL,
    industry_supervisor_phone  VARCHAR(40),
    status                     VARCHAR(20)  NOT NULL DEFAULT 'PENDING'
                               CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN')),
    decision_reason            TEXT,
    decided_by                 BIGINT       REFERENCES app_user(id),
    decided_at                 TIMESTAMP,
    internal_supervisor_id     BIGINT       REFERENCES app_user(id),
    internal_role              VARCHAR(20)  CHECK (internal_role IN ('SUPERVISOR', 'CO_SUPERVISOR')),
    created_at                 TIMESTAMP    NOT NULL DEFAULT NOW(),
    CHECK (end_date > start_date)
);

-- One active (pending or approved) application per student, enforced by the database as well.
CREATE UNIQUE INDEX uq_active_placement ON placement_application (student_id)
    WHERE status IN ('PENDING', 'APPROVED');
CREATE INDEX idx_placement_status ON placement_application (status, created_at);

CREATE TABLE placement_decision_log (
    id             BIGSERIAL PRIMARY KEY,
    application_id BIGINT      NOT NULL REFERENCES placement_application(id) ON DELETE CASCADE,
    action         VARCHAR(20) NOT NULL CHECK (action IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'WITHDRAWN')),
    reason         TEXT,
    actor_id       BIGINT      NOT NULL REFERENCES app_user(id),
    created_at     TIMESTAMP   NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_placement_log_application ON placement_decision_log (application_id, created_at);
