-- V12 (F23): project prototype release and repository tracking (PROJECT track only).
-- A group links one GitHub repository (checked through the GitHub REST API), publishes one release per phase
-- tied to a Git tag, and the supervisor sees per-member commit counts as contribution evidence.
-- Whether a release is locked is NOT stored: it is worked out from the phase deadline (submission_window plus extension).

-- The GitHub repository of a project group (one per group).
CREATE TABLE project_repository (
    id              BIGSERIAL PRIMARY KEY,
    group_id        BIGINT       NOT NULL UNIQUE REFERENCES student_group(id) ON DELETE CASCADE,
    repo_url        VARCHAR(300) NOT NULL CHECK (repo_url LIKE 'https://github.com/%'),
    owner_name      VARCHAR(100) NOT NULL,
    repo_name       VARCHAR(100) NOT NULL,
    default_branch  VARCHAR(100) NOT NULL,
    linked_by       BIGINT       NOT NULL REFERENCES app_user(id),
    verified_at     TIMESTAMP    NOT NULL,
    linked_at       TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- The GitHub username of each group member, so commits can be matched to people.
CREATE TABLE member_github_account (
    id            BIGSERIAL PRIMARY KEY,
    group_id      BIGINT       NOT NULL REFERENCES student_group(id) ON DELETE CASCADE,
    user_id       BIGINT       NOT NULL REFERENCES app_user(id),
    github_login  VARCHAR(100) NOT NULL CHECK (length(trim(github_login)) > 0),
    created_at    TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_member_github_user UNIQUE (group_id, user_id)
);

-- A GitHub username can belong to only one member of a group (case does not matter).
CREATE UNIQUE INDEX uq_member_github_login ON member_github_account (group_id, lower(github_login));

-- One release per group and phase, tied to a Git tag that exists in the linked repository.
CREATE TABLE project_release (
    id               BIGSERIAL PRIMARY KEY,
    group_id         BIGINT       NOT NULL REFERENCES student_group(id) ON DELETE CASCADE,
    repository_id    BIGINT       NOT NULL REFERENCES project_repository(id),
    phase            VARCHAR(20)  NOT NULL CHECK (phase IN ('PRE_THESIS_1','PRE_THESIS_2','FINAL')),
    tag_name         VARCHAR(100) NOT NULL CHECK (length(trim(tag_name)) > 0),
    tag_commit_sha   VARCHAR(64)  NOT NULL,
    title            VARCHAR(150) NOT NULL CHECK (length(trim(title)) > 0),
    release_notes    TEXT         NOT NULL CHECK (length(trim(release_notes)) > 0),
    demo_video_url   VARCHAR(500) NOT NULL CHECK (demo_video_url LIKE 'http://%' OR demo_video_url LIKE 'https://%'),
    published_by     BIGINT       NOT NULL REFERENCES app_user(id),
    published_at     TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_release_group_phase UNIQUE (group_id, phase),
    -- One tag serves only one phase of the same repository.
    CONSTRAINT uq_release_repo_tag UNIQUE (repository_id, tag_name)
);

CREATE INDEX idx_project_release_group ON project_release (group_id);

-- Per-author commit counts up to the release tag, saved when the release is published (contribution evidence).
-- user_id is filled when the GitHub username matches a member (member_github_account); otherwise it stays empty.
CREATE TABLE release_commit_summary (
    id               BIGSERIAL PRIMARY KEY,
    release_id       BIGINT       NOT NULL REFERENCES project_release(id) ON DELETE CASCADE,
    github_login     VARCHAR(100) NOT NULL,
    user_id          BIGINT       REFERENCES app_user(id),
    commit_count     INTEGER      NOT NULL CHECK (commit_count > 0),
    last_commit_at   TIMESTAMP,
    CONSTRAINT uq_summary_release_login UNIQUE (release_id, github_login)
);

CREATE INDEX idx_release_commit_summary_release ON release_commit_summary (release_id);
