-- V6: scoop_web_links — deduplication table for WEB_LINK scoops
CREATE TABLE IF NOT EXISTS scoop_web_links (
    id             UUID          PRIMARY KEY,
    scoop_id       UUID          NOT NULL UNIQUE REFERENCES scoops(id) ON DELETE CASCADE,
    normalized_url VARCHAR(2048) NOT NULL UNIQUE,
    original_url   VARCHAR(2048) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_scoop_web_links_normalized_url ON scoop_web_links(normalized_url);
