-- V20 (F14): the title and abstract a group registers for its research topic. F14 compares a new title and
-- abstract with these rows (and with the F5 topic posts) using TF-IDF cosine similarity.
CREATE TABLE registered_topic (
    id             BIGSERIAL PRIMARY KEY,
    group_id       BIGINT        NOT NULL UNIQUE REFERENCES student_group(id) ON DELETE CASCADE,
    title          VARCHAR(200)  NOT NULL CHECK (length(trim(title)) > 0),
    abstract_text  TEXT          NOT NULL CHECK (length(trim(abstract_text)) > 0),
    registered_by  BIGINT        NOT NULL REFERENCES app_user(id),
    created_at     TIMESTAMP     NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMP     NOT NULL DEFAULT NOW()
);
