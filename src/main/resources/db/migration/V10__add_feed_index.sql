-- V10: partial index on scoops for the READER approved feed
-- Covers the query: WHERE status = 'APPROVED' ORDER BY created_at DESC
-- Partial index means only approved rows are indexed — small, fast, cache-friendly.
CREATE INDEX IF NOT EXISTS idx_scoops_approved_created_desc
    ON scoops (created_at DESC)
    WHERE status = 'APPROVED';
