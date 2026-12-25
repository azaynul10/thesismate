-- V25 (F24): requirements and acceptance test cases of project groups, demos and the Pass/Fail results.
CREATE TABLE project_requirement (
    id          BIGSERIAL PRIMARY KEY,
    group_id    BIGINT       NOT NULL REFERENCES student_group(id) ON DELETE CASCADE,
    req_no      INTEGER      NOT NULL CHECK (req_no > 0),
    title       VARCHAR(300) NOT NULL CHECK (length(trim(title)) > 0),
    created_by  BIGINT       NOT NULL REFERENCES app_user(id),
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_project_requirement_no UNIQUE (group_id, req_no)
);

CREATE TABLE acceptance_test_case (
    id               BIGSERIAL PRIMARY KEY,
    requirement_id   BIGINT       NOT NULL REFERENCES project_requirement(id) ON DELETE CASCADE,
    title            VARCHAR(180) NOT NULL CHECK (length(trim(title)) > 0),
    steps            TEXT         NOT NULL CHECK (length(trim(steps)) > 0),
    expected_result  TEXT         NOT NULL CHECK (length(trim(expected_result)) > 0),
    created_by       BIGINT       NOT NULL REFERENCES app_user(id),
    created_at       TIMESTAMP    NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_acceptance_case_requirement ON acceptance_test_case (requirement_id);

-- A demo always shows an F23 release.
CREATE TABLE project_demo (
    id            BIGSERIAL PRIMARY KEY,
    group_id      BIGINT       NOT NULL REFERENCES student_group(id) ON DELETE CASCADE,
    release_id    BIGINT       NOT NULL REFERENCES project_release(id),
    phase         VARCHAR(20)  NOT NULL CHECK (phase IN ('PRE_THESIS_1', 'PRE_THESIS_2', 'FINAL')),
    scheduled_at  TIMESTAMP    NOT NULL,
    location      VARCHAR(300) NOT NULL CHECK (length(trim(location)) > 0),
    status        VARCHAR(20)  NOT NULL DEFAULT 'SCHEDULED' CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED')),
    scheduled_by  BIGINT       NOT NULL REFERENCES app_user(id),
    created_at    TIMESTAMP    NOT NULL DEFAULT NOW(),
    completed_by  BIGINT       REFERENCES app_user(id),
    completed_at  TIMESTAMP,
    version       BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_project_demo_completed CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL))
);
CREATE INDEX idx_project_demo_group ON project_demo (group_id, scheduled_at);
-- A group prepares one demo at a time.
CREATE UNIQUE INDEX uq_project_demo_open ON project_demo (group_id) WHERE status = 'SCHEDULED';

-- No cascade from the test case: a case with a result is part of the record and cannot be deleted.
CREATE TABLE demo_result (
    id            BIGSERIAL PRIMARY KEY,
    demo_id       BIGINT    NOT NULL REFERENCES project_demo(id) ON DELETE CASCADE,
    test_case_id  BIGINT    NOT NULL REFERENCES acceptance_test_case(id),
    passed        BOOLEAN   NOT NULL,
    notes         TEXT,
    marked_by     BIGINT    NOT NULL REFERENCES app_user(id),
    marked_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_demo_result UNIQUE (demo_id, test_case_id),
    CONSTRAINT ck_demo_result_fail_notes CHECK (passed OR length(trim(coalesce(notes, ''))) > 0)
);
CREATE INDEX idx_demo_result_case ON demo_result (test_case_id);
