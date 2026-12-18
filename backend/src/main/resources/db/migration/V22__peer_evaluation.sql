-- V22 (F9): confidential peer ratings, one row per rater, teammate and milestone.
CREATE TABLE peer_rating (
    id            BIGSERIAL PRIMARY KEY,
    milestone_id  BIGINT    NOT NULL REFERENCES milestone(id) ON DELETE CASCADE,
    rater_id      BIGINT    NOT NULL REFERENCES app_user(id),
    ratee_id      BIGINT    NOT NULL REFERENCES app_user(id),
    contribution  INTEGER   NOT NULL CHECK (contribution BETWEEN 1 AND 5),
    reliability   INTEGER   NOT NULL CHECK (reliability BETWEEN 1 AND 5),
    communication INTEGER   NOT NULL CHECK (communication BETWEEN 1 AND 5),
    quality       INTEGER   NOT NULL CHECK (quality BETWEEN 1 AND 5),
    submitted_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    -- once per milestone: a rating cannot be repeated or changed
    CONSTRAINT uq_peer_rating UNIQUE (milestone_id, rater_id, ratee_id),
    -- no self-rating
    CONSTRAINT ck_peer_no_self CHECK (rater_id <> ratee_id)
);

CREATE INDEX idx_peer_rating_milestone_ratee ON peer_rating (milestone_id, ratee_id);
