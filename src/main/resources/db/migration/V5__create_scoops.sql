-- V5: scoops — core moderation queue
CREATE TABLE IF NOT EXISTS scoops (
    id             UUID         PRIMARY KEY,
    description    TEXT         NOT NULL,
    type           VARCHAR(20)  NOT NULL CHECK (type IN ('IMAGE','WEB_LINK','REACTION')),
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING'
                               CHECK (status IN ('PENDING','IN_REVIEW','APPROVED','REJECTED')),
    reviewer_id    UUID         REFERENCES users(id),
    reviewed_at    TIMESTAMPTZ,
    reviewer_notes TEXT,
    owner_type     VARCHAR(10)  NOT NULL CHECK (owner_type IN ('USER','FEED')),
    owner_user_id  UUID         REFERENCES users(id),
    owner_feed_id  UUID         REFERENCES public_feeds(id),
    storage_path   VARCHAR(1024),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    -- Exactly one owner must be set
    CONSTRAINT chk_owner CHECK (
        (owner_type = 'USER' AND owner_user_id IS NOT NULL AND owner_feed_id IS NULL) OR
        (owner_type = 'FEED' AND owner_feed_id IS NOT NULL AND owner_user_id IS NULL)
    ),
    -- WEB_LINK scoops must NOT have a storage_path; others may
    CONSTRAINT chk_storage_path CHECK (
        (type = 'WEB_LINK' AND storage_path IS NULL) OR
        (type <> 'WEB_LINK')
    )
);

CREATE INDEX IF NOT EXISTS idx_scoops_status ON scoops(status);
CREATE INDEX IF NOT EXISTS idx_scoops_type   ON scoops(type);
CREATE INDEX IF NOT EXISTS idx_scoops_owner_user ON scoops(owner_user_id) WHERE owner_user_id IS NOT NULL;
