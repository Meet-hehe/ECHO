-- ==========================================
-- ECHO Phase 8.6: Storage Cleanup & RLS
-- ==========================================

-- 1. Ensure Storage RLS allows users to delete their own media
-- This policy assumes objects are stored in paths starting with the User's UUID.
-- Format: {user_id}/{filename}

DROP POLICY IF EXISTS "Users can delete their own media" ON storage.objects;

CREATE POLICY "Users can delete their own media"
ON storage.objects
FOR DELETE
TO authenticated
USING (
  bucket_id = 'echo-media'
  AND (storage.foldername(name))[1] = auth.uid()::text
);

-- 2. Optional: Audit Table for Orphan Media Tracking
-- This can be used by a server-side script to verify which files in Storage
-- no longer have a corresponding record in the 'echos' table.

CREATE TABLE IF NOT EXISTS deleted_echos_audit (
    echo_id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    media_paths TEXT[] NOT NULL,
    deleted_at TIMESTAMPTZ DEFAULT now()
);

-- 3. Trigger to log deletions for future deep-cleanup
CREATE OR REPLACE FUNCTION log_echo_deletion()
RETURNS TRIGGER AS $$
BEGIN
    INSERT INTO deleted_echos_audit (echo_id, user_id, media_paths)
    VALUES (
        OLD.id,
        OLD.user_id,
        ARRAY(
            SELECT jsonb_array_elements_text(OLD.media_items->'url')
            UNION ALL
            SELECT OLD.media_url
            WHERE OLD.media_url IS NOT NULL
        )
    );
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tr_log_echo_deletion ON echos;
CREATE TRIGGER tr_log_echo_deletion
BEFORE DELETE ON echos
FOR EACH ROW
EXECUTE FUNCTION log_echo_deletion();
