-- ==========================================
-- ECHO Phase 6.6: Platform-Wide Block Filtering
-- ==========================================

-- 1. OPTIMIZATION INDEXES
-- These ensure that checking the block status remains instant as the user base grows.
CREATE INDEX IF NOT EXISTS idx_blocks_blocker_id ON blocks(blocker_id);
CREATE INDEX IF NOT EXISTS idx_blocks_blocked_id ON blocks(blocked_id);

-- 2. ECHOS TABLE
-- Ensures that blocked users cannot see each other's posts in any feed or on the map.
DROP POLICY IF EXISTS "Echos are public" ON echos;
DROP POLICY IF EXISTS "Echos visibility with blocks" ON echos;

CREATE POLICY "Echos visibility with blocks"
ON echos
FOR SELECT
TO authenticated
USING (
  NOT EXISTS (
    SELECT 1 FROM blocks
    WHERE (blocker_id = auth.uid() AND blocked_id = echos.user_id)
    OR (blocker_id = echos.user_id AND blocked_id = auth.uid())
  )
);

-- 3. COMMENTS TABLE
-- Prevents blocked users from seeing each other's comments on any Echo.
DROP POLICY IF EXISTS "Public read likes/comments" ON comments;
DROP POLICY IF EXISTS "Comments visibility with blocks" ON comments;

CREATE POLICY "Comments visibility with blocks"
ON comments
FOR SELECT
TO authenticated
USING (
  NOT EXISTS (
    SELECT 1 FROM blocks
    WHERE (blocker_id = auth.uid() AND blocked_id = comments.user_id)
    OR (blocker_id = comments.user_id AND blocked_id = auth.uid())
  )
);

-- 4. LIKES TABLE
-- Ensures the like counts and heart states accurately reflect only safe interactions.
DROP POLICY IF EXISTS "Likes visibility with blocks" ON likes;

CREATE POLICY "Likes visibility with blocks"
ON likes
FOR SELECT
TO authenticated
USING (
  NOT EXISTS (
    SELECT 1 FROM blocks
    WHERE (blocker_id = auth.uid() AND blocked_id = likes.user_id)
    OR (blocker_id = likes.user_id AND blocked_id = auth.uid())
  )
);

-- 5. CHAT_ROOMS TABLE
-- Conversations involving a blocked user instantly disappear from the inbox.
DROP POLICY IF EXISTS "Users see own rooms" ON chat_rooms;
DROP POLICY IF EXISTS "Chat rooms visibility with blocks" ON chat_rooms;

CREATE POLICY "Chat rooms visibility with blocks"
ON chat_rooms
FOR SELECT
TO authenticated
USING (
  (auth.uid() = participant_1 OR auth.uid() = participant_2)
  AND NOT EXISTS (
    SELECT 1 FROM blocks
    WHERE (blocker_id = participant_1 AND blocked_id = participant_2)
    OR (blocker_id = participant_2 AND blocked_id = participant_1)
  )
);

-- 6. MESSAGES TABLE
-- Hard-locks the actual message data between blocked users.
DROP POLICY IF EXISTS "Users see own messages" ON messages;
DROP POLICY IF EXISTS "Messages visibility with blocks" ON messages;

CREATE POLICY "Messages visibility with blocks"
ON messages
FOR SELECT
TO authenticated
USING (
  EXISTS (
    SELECT 1 FROM chat_rooms
    WHERE id = messages.room_id
    AND (participant_1 = auth.uid() OR participant_2 = auth.uid())
    AND NOT EXISTS (
      SELECT 1 FROM blocks
      WHERE (blocker_id = participant_1 AND blocked_id = participant_2)
      OR (blocker_id = participant_2 AND blocked_id = participant_1)
    )
  )
);

-- 7. FOLLOWS TABLE
-- Blocked users are removed from followers/following counts and profile stats.
DROP POLICY IF EXISTS "Follow relationships are public" ON follows;
DROP POLICY IF EXISTS "Follows visibility with blocks" ON follows;

CREATE POLICY "Follows visibility with blocks"
ON follows
FOR SELECT
TO authenticated
USING (
  NOT EXISTS (
    SELECT 1 FROM blocks
    WHERE (blocker_id = auth.uid() AND (blocked_id = follower_id OR blocked_id = following_id))
    OR (auth.uid() = blocked_id AND (blocker_id = follower_id OR blocked_id = following_id))
  )
);

-- 8. NOTIFICATIONS TABLE
-- Activity alerts from blocked users are hidden from the Activity feed.
DROP POLICY IF EXISTS "Users view own notifications" ON notifications;
DROP POLICY IF EXISTS "Notifications visibility with blocks" ON notifications;

CREATE POLICY "Notifications visibility with blocks"
ON notifications
FOR SELECT
TO authenticated
USING (
  recipient_id = auth.uid()
  AND NOT EXISTS (
    SELECT 1 FROM blocks
    WHERE (blocker_id = auth.uid() AND blocked_id = notifications.actor_id)
    OR (blocker_id = notifications.actor_id AND blocked_id = auth.uid())
  )
);
