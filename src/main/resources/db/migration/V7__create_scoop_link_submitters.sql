-- V7: scoop_link_submitters — tracks all users who submitted the same URL
CREATE TABLE IF NOT EXISTS scoop_link_submitters (
    scoop_id     UUID        NOT NULL REFERENCES scoops(id) ON DELETE CASCADE,
    user_id      UUID        NOT NULL REFERENCES users(id)  ON DELETE CASCADE,
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (scoop_id, user_id)
);
