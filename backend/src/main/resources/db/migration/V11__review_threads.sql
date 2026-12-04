-- V11 (F12): supervisor review of a report version. A supervisor opens a thread on one section of one version,
-- the group and the supervisor reply, and the supervisor resolves the thread or requests a revision.
CREATE TABLE review_thread (
    id                 BIGSERIAL PRIMARY KEY,
    report_version_id  BIGINT       NOT NULL REFERENCES report_version(id) ON DELETE CASCADE,
    section_label      VARCHAR(150) NOT NULL,
    page_number        INTEGER      CHECK (page_number IS NULL OR page_number > 0),
    status             VARCHAR(25)  NOT NULL DEFAULT 'OPEN'
                       CHECK (status IN ('OPEN', 'RESOLVED', 'REVISION_REQUESTED')),
    created_by         BIGINT       NOT NULL REFERENCES app_user(id),
    created_at         TIMESTAMP    NOT NULL DEFAULT NOW(),
    closed_by          BIGINT       REFERENCES app_user(id),
    closed_at          TIMESTAMP
);

CREATE INDEX idx_review_thread_version ON review_thread (report_version_id);

CREATE TABLE review_message (
    id          BIGSERIAL PRIMARY KEY,
    thread_id   BIGINT    NOT NULL REFERENCES review_thread(id) ON DELETE CASCADE,
    author_id   BIGINT    NOT NULL REFERENCES app_user(id),
    body        TEXT      NOT NULL CHECK (length(trim(body)) > 0),
    created_at  TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_review_message_thread ON review_message (thread_id);
