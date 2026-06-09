CREATE TABLE notification_settings (
    id          UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID         NOT NULL REFERENCES users(id),
    channel     VARCHAR(50)  NOT NULL,
    recipient   VARCHAR(255) NOT NULL,
    enabled     BOOLEAN      NOT NULL DEFAULT true,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, channel)
);

CREATE INDEX idx_notification_settings_user_id ON notification_settings(user_id) WHERE enabled = true;
