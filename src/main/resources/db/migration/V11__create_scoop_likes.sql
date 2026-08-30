-- V11: scoop_likes — tracks user likes on approved scoops
CREATE TABLE IF NOT EXISTS scoop_likes (
    scoop_id   UUID        NOT NULL REFERENCES scoops(id) ON DELETE CASCADE,
    user_id    UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (scoop_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_scoop_likes_scoop_id ON scoop_likes(scoop_id);
CREATE INDEX IF NOT EXISTS idx_scoop_likes_user_id ON scoop_likes(user_id);
