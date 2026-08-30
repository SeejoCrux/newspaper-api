-- V9: add credit column to scoops
-- Nullable because feed-ingested scoops don't have an explicit credit.
ALTER TABLE scoops ADD COLUMN IF NOT EXISTS credit TEXT;
