-- V12: tags and scoop_tags — categorization for approved scoops
CREATE TABLE IF NOT EXISTS tags (
    id         UUID         PRIMARY KEY,
    name       VARCHAR(100) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_tags_name ON tags(name);

CREATE TABLE IF NOT EXISTS scoop_tags (
    scoop_id   UUID        NOT NULL REFERENCES scoops(id) ON DELETE CASCADE,
    tag_id     UUID        NOT NULL REFERENCES tags(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (scoop_id, tag_id)
);

CREATE INDEX IF NOT EXISTS idx_scoop_tags_tag_id ON scoop_tags(tag_id);
CREATE INDEX IF NOT EXISTS idx_scoop_tags_scoop_id ON scoop_tags(scoop_id);
