CREATE TABLE notification (
    id           BIGSERIAL PRIMARY KEY,
    recipient_id BIGINT        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    type         VARCHAR(40)   NOT NULL,
    title        VARCHAR(200)  NOT NULL,
    message      VARCHAR(1000) NOT NULL,
    link         VARCHAR(255),
    created_at   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    read_at      TIMESTAMP
);

CREATE INDEX idx_notification_recipient_created ON notification (recipient_id, created_at DESC);
CREATE INDEX idx_notification_unread ON notification (recipient_id) WHERE read_at IS NULL;

CREATE TABLE notification_preference (
    id      BIGSERIAL PRIMARY KEY,
    user_id BIGINT      NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    type    VARCHAR(40) NOT NULL,
    enabled BOOLEAN     NOT NULL,
    CONSTRAINT uq_notification_preference UNIQUE (user_id, type)
);