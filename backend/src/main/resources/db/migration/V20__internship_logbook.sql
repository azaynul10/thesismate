-- V20 (F22): weekly internship logbook, secure links for the industry supervisor, the industry evaluation,
-- the internal supervisor's mark and the coordinator's weights for combining the two.

-- A link sent to the industry supervisor. Only the SHA-256 hash of the token is stored, so a database
-- leak does not give anyone a working link.
CREATE TABLE industry_link (
    id           BIGSERIAL PRIMARY KEY,
    placement_id BIGINT      NOT NULL REFERENCES placement_application(id) ON DELETE CASCADE,
    token_hash   VARCHAR(64) NOT NULL UNIQUE,
    created_by   BIGINT      NOT NULL REFERENCES app_user(id),
    created_at   TIMESTAMP   NOT NULL DEFAULT NOW(),
    expires_at   TIMESTAMP   NOT NULL,
    revoked_at   TIMESTAMP,
    last_used_at TIMESTAMP,
    CHECK (expires_at > created_at)
);
CREATE INDEX idx_industry_link_placement ON industry_link (placement_id, created_at DESC);

-- One entry per placement week. A VERIFIED entry is locked.
CREATE TABLE logbook_entry (
    id           BIGSERIAL PRIMARY KEY,
    placement_id BIGINT      NOT NULL REFERENCES placement_application(id) ON DELETE CASCADE,
    week_number  INTEGER     NOT NULL CHECK (week_number >= 1),
    tasks        TEXT        NOT NULL,
    hours        INTEGER     NOT NULL CHECK (hours BETWEEN 1 AND 80),
    learning     TEXT        NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED' CHECK (status IN ('SUBMITTED', 'VERIFIED')),
    submitted_at TIMESTAMP   NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMP   NOT NULL DEFAULT NOW(),
    verified_at  TIMESTAMP,
    verified_via BIGINT      REFERENCES industry_link(id),
    CONSTRAINT uq_logbook_week UNIQUE (placement_id, week_number),
    CHECK (status <> 'VERIFIED' OR verified_at IS NOT NULL)
);

-- Remembers which unverified weeks the internal supervisor was already told about, so the daily job
-- flags each week once.
CREATE TABLE logbook_flag_notice (
    id           BIGSERIAL PRIMARY KEY,
    placement_id BIGINT    NOT NULL REFERENCES placement_application(id) ON DELETE CASCADE,
    week_number  INTEGER   NOT NULL,
    notified_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_logbook_flag_notice UNIQUE (placement_id, week_number)
);

-- The final evaluation from the industry supervisor, ratings 1 to 5. One per placement.
CREATE TABLE industry_evaluation (
    id               BIGSERIAL PRIMARY KEY,
    placement_id     BIGINT    NOT NULL UNIQUE REFERENCES placement_application(id) ON DELETE CASCADE,
    technical        INTEGER   NOT NULL CHECK (technical BETWEEN 1 AND 5),
    communication    INTEGER   NOT NULL CHECK (communication BETWEEN 1 AND 5),
    professionalism  INTEGER   NOT NULL CHECK (professionalism BETWEEN 1 AND 5),
    initiative       INTEGER   NOT NULL CHECK (initiative BETWEEN 1 AND 5),
    comment          TEXT,
    submitted_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    submitted_via    BIGINT    REFERENCES industry_link(id)
);

-- The internal (faculty) supervisor's mark out of 100. One per placement.
CREATE TABLE internal_mark (
    id           BIGSERIAL PRIMARY KEY,
    placement_id BIGINT       NOT NULL UNIQUE REFERENCES placement_application(id) ON DELETE CASCADE,
    mark         NUMERIC(5,2) NOT NULL CHECK (mark >= 0 AND mark <= 100),
    comment      TEXT,
    entered_by   BIGINT       NOT NULL REFERENCES app_user(id),
    entered_at   TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- Exactly one row (id = 1): the coordinator's weights for the combined mark, always adding up to 100.
CREATE TABLE evaluation_weights (
    id              INTEGER   PRIMARY KEY CHECK (id = 1),
    internal_weight INTEGER   NOT NULL,
    industry_weight INTEGER   NOT NULL,
    updated_by      BIGINT    REFERENCES app_user(id),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    CHECK (internal_weight BETWEEN 0 AND 100),
    CHECK (industry_weight BETWEEN 0 AND 100),
    CHECK (internal_weight + industry_weight = 100)
);
INSERT INTO evaluation_weights (id, internal_weight, industry_weight) VALUES (1, 50, 50);
