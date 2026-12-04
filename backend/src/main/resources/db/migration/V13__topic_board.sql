-- V13 (F5): supervisors publish thesis topics and project ideas; groups apply through an F7 request.
CREATE TABLE topic_post (
    id                BIGSERIAL PRIMARY KEY,
    supervisor_id     BIGINT       NOT NULL REFERENCES app_user(id),
    track             VARCHAR(20)  NOT NULL CHECK (track IN ('THESIS', 'PROJECT')),
    semester          VARCHAR(30)  NOT NULL,
    title             VARCHAR(200) NOT NULL,
    problem_statement TEXT         NOT NULL,
    prerequisites     TEXT,
    positions         INT          NOT NULL CHECK (positions BETWEEN 1 AND 10),
    deadline          DATE         NOT NULL,
    status            VARCHAR(20)  NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'FILLED', 'CLOSED')),
    created_at        TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMP    NOT NULL DEFAULT NOW(),
    closed_at         TIMESTAMP
);

CREATE INDEX idx_topic_post_board ON topic_post (semester, track, status);
CREATE INDEX idx_topic_post_supervisor ON topic_post (supervisor_id);

-- A supervision request may be an application to one topic post.
ALTER TABLE supervision_request ADD COLUMN topic_post_id BIGINT REFERENCES topic_post(id);
CREATE INDEX idx_request_topic_status ON supervision_request (topic_post_id, status);
