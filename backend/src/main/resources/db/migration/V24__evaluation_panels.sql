-- V24 (F19): evaluation panels per group and phase, independent rubric scores and the released result.
CREATE TABLE evaluation_panel (
    id               BIGSERIAL PRIMARY KEY,
    group_id         BIGINT       NOT NULL REFERENCES student_group(id) ON DELETE CASCADE,
    phase            VARCHAR(20)  NOT NULL CHECK (phase IN ('PRE_THESIS_1', 'PRE_THESIS_2', 'FINAL')),
    attempt          INTEGER      NOT NULL DEFAULT 1 CHECK (attempt > 0),
    outcome          VARCHAR(20)  CHECK (outcome IN ('PROMOTED', 'NOT_PROMOTED', 'INCOMPLETE', 'COMPLETED')),
    average_percent  NUMERIC(5,2) CHECK (average_percent BETWEEN 0 AND 100),
    created_by       BIGINT       NOT NULL REFERENCES app_user(id),
    created_at       TIMESTAMP    NOT NULL DEFAULT NOW(),
    released_at      TIMESTAMP,
    version          BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uq_evaluation_panel_attempt UNIQUE (group_id, phase, attempt),
    CONSTRAINT ck_evaluation_panel_release CHECK
        ((released_at IS NULL AND outcome IS NULL AND average_percent IS NULL)
      OR (released_at IS NOT NULL AND outcome IS NOT NULL AND average_percent IS NOT NULL))
);
-- A group has at most one panel that is still scoring.
CREATE UNIQUE INDEX uq_evaluation_panel_open ON evaluation_panel (group_id) WHERE released_at IS NULL;

CREATE TABLE panel_evaluator (
    id            BIGSERIAL PRIMARY KEY,
    panel_id      BIGINT    NOT NULL REFERENCES evaluation_panel(id) ON DELETE CASCADE,
    evaluator_id  BIGINT    NOT NULL REFERENCES app_user(id),
    submitted_at  TIMESTAMP,
    convinced     BOOLEAN,
    comment       TEXT,
    CONSTRAINT uq_panel_evaluator UNIQUE (panel_id, evaluator_id),
    CONSTRAINT ck_panel_evaluator_submitted CHECK ((submitted_at IS NULL) = (convinced IS NULL))
);
CREATE INDEX idx_panel_evaluator_user ON panel_evaluator (evaluator_id);

-- Points per rubric criterion. The rubrics themselves are in EvaluationRubrics.
CREATE TABLE evaluation_score (
    panel_evaluator_id  BIGINT      NOT NULL REFERENCES panel_evaluator(id) ON DELETE CASCADE,
    criterion_key       VARCHAR(40) NOT NULL,
    points              INTEGER     NOT NULL CHECK (points BETWEEN 0 AND 100),
    PRIMARY KEY (panel_evaluator_id, criterion_key)
);
