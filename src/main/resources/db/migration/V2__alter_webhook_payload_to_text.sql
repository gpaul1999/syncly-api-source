-- Change payload from JSONB to TEXT so Spring Data R2DBC can map it directly
-- to String without a custom codec. JSONB indexing is not required for MVP.
ALTER TABLE webhook_events ALTER COLUMN payload TYPE TEXT USING payload::text;
