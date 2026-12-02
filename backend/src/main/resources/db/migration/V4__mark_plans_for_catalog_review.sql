-- Existing plans remain intact when catalog offerings change. The importer removes
-- obsolete selections and marks the affected plans for review.
ALTER TABLE plans ADD COLUMN needs_review BOOLEAN NOT NULL DEFAULT FALSE;
