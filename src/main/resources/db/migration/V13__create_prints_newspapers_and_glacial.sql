-- V13: prints, newspapers, and glacial_contents

CREATE TABLE IF NOT EXISTS prints (
    id                 UUID        PRIMARY KEY,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_user_id UUID        REFERENCES users(id),
    status             VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
                                   CHECK (status IN ('DRAFT', 'PUBLISHED', 'DISCARDED'))
);

CREATE TABLE IF NOT EXISTS print_sections (
    id         UUID         PRIMARY KEY,
    print_id   UUID         NOT NULL REFERENCES prints(id) ON DELETE CASCADE,
    tag_name   VARCHAR(100) NOT NULL,
    ordinal    INT          NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_print_sections_print_id ON print_sections(print_id);

CREATE TABLE IF NOT EXISTS print_pages (
    id              UUID          PRIMARY KEY,
    print_id        UUID          NOT NULL REFERENCES prints(id) ON DELETE CASCADE,
    section_id      UUID          NOT NULL REFERENCES print_sections(id) ON DELETE CASCADE,
    page_number     INT           NOT NULL,
    scoop_id        UUID          REFERENCES scoops(id) ON DELETE SET NULL,
    is_random       BOOLEAN       NOT NULL DEFAULT FALSE,
    title           VARCHAR(255)  NOT NULL,
    content_type    VARCHAR(20)   NOT NULL,
    content_path    VARCHAR(1024),
    web_link_url    VARCHAR(2048),
    screenshot_path VARCHAR(1024),
    credit          TEXT,
    owner_info      VARCHAR(255)
);

CREATE INDEX IF NOT EXISTS idx_print_pages_print_id ON print_pages(print_id);
CREATE INDEX IF NOT EXISTS idx_print_pages_section_id ON print_pages(section_id);

CREATE TABLE IF NOT EXISTS newspapers (
    id                  UUID          PRIMARY KEY,
    print_id            UUID          NOT NULL REFERENCES prints(id),
    issue_number        INT           NOT NULL UNIQUE,
    headline            VARCHAR(255)  NOT NULL,
    message             VARCHAR(100)  NOT NULL,
    archive_rule        VARCHAR(30)   NOT NULL
                                      CHECK (archive_rule IN ('NO_ARCHIVE', 'ARCHIVE_PUBLISHED_ONLY', 'ARCHIVE_PERIOD')),
    pdf_storage_path    VARCHAR(1024) NOT NULL,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    deleted_at          TIMESTAMPTZ,
    deleted_by_user_id  UUID          REFERENCES users(id),
    deletion_reason     TEXT
);

CREATE INDEX IF NOT EXISTS idx_newspapers_issue_number ON newspapers(issue_number);
CREATE INDEX IF NOT EXISTS idx_newspapers_created_at ON newspapers(created_at DESC);

CREATE TABLE IF NOT EXISTS glacial_contents (
    id                      UUID          PRIMARY KEY,
    original_scoop_id       UUID          NOT NULL,
    description             TEXT          NOT NULL,
    type                    VARCHAR(20)   NOT NULL,
    credit                  TEXT,
    owner_type              VARCHAR(10)   NOT NULL,
    owner_user_id           UUID,
    owner_feed_id           UUID,
    compressed_storage_path VARCHAR(1024) NOT NULL,
    web_link_url            VARCHAR(2048),
    archived_at             TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    archived_by_newspaper_id UUID         REFERENCES newspapers(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_glacial_contents_archived_at ON glacial_contents(archived_at DESC);
