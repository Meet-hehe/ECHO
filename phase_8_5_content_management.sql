-- ==========================================
-- ECHO Phase 8.5: Content Management + Carousels
-- ==========================================

-- 1. Add media_items (JSONB) for Carousel support
ALTER TABLE echos
ADD COLUMN IF NOT EXISTS media_items JSONB DEFAULT '[]'::jsonb;

-- 2. ECHO DELETION RLS
-- Users can only delete their own echoes.
DROP POLICY IF EXISTS "Users delete own echos" ON echos;
CREATE POLICY "Users delete own echos"
ON echos
FOR DELETE
TO authenticated
USING (user_id = auth.uid());

-- 3. COMMENT DELETION RLS
-- Users can only delete their own comments.
DROP POLICY IF EXISTS "Users delete own comments" ON comments;
CREATE POLICY "Users delete own comments"
ON comments
FOR DELETE
TO authenticated
USING (user_id = auth.uid());

-- 4. MESSAGE DELETION RLS
-- Users can only delete their own messages.
DROP POLICY IF EXISTS "Users delete own messages" ON messages;
CREATE POLICY "Users delete own messages"
ON messages
FOR DELETE
TO authenticated
USING (sender_id = auth.uid());

-- 5. Explanation
-- - media_items: Stores an array of media objects (url, type, width, height, etc.)
-- - Delete policies ensure only the owner can remove their content.
-- - Message deletion follows a "Delete for Everyone" model because both participants
--   view the same row in the messages table.
