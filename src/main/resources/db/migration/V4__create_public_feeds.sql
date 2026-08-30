-- V4: public_feeds table for managed RSS/Atom sources
CREATE TABLE IF NOT EXISTS public_feeds (
    id                    UUID        PRIMARY KEY,
    name                  VARCHAR(255) NOT NULL,
    url                   VARCHAR(2048) NOT NULL UNIQUE,
    poll_interval_seconds INTEGER     NOT NULL,
    last_polled_at        TIMESTAMPTZ,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_user_id    UUID        NOT NULL REFERENCES users(id)
);
