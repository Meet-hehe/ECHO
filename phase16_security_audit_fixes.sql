-- ==========================================
-- ECHO Phase 16: Security Audit & Integrity Fixes
-- ==========================================

-- 1. HARDEN BLOCKS SELECT POLICY
-- Allow both blocker and blocked to see the block record so 'isBlocked' checks work.
DROP POLICY IF EXISTS "Users can view their own blocks" ON public.blocks;
CREATE POLICY "Users can view their own blocks"
ON public.blocks FOR SELECT
TO authenticated
USING (auth.uid() = blocker_id OR auth.uid() = blocked_id);

-- 2. HARDEN ECHOS SELECT POLICY (Private Accounts & Blocks)
DROP POLICY IF EXISTS "Echos visibility with blocks" ON public.echos;
DROP POLICY IF EXISTS "Echos are public" ON public.echos;

CREATE POLICY "Echos visibility for safe discovery"
ON public.echos
FOR SELECT
TO authenticated
USING (
  (
    -- 1. I am the owner
    user_id = auth.uid()
    OR
    -- 2. The creator's profile is public
    EXISTS (
      SELECT 1 FROM public.profiles
      WHERE id = echos.user_id AND is_private = false
    )
    OR
    -- 3. I am an accepted follower
    EXISTS (
      SELECT 1 FROM public.follows
      WHERE following_id = echos.user_id AND follower_id = auth.uid() AND status = 'accepted'
    )
  )
  AND
  -- 4. No block exists in either direction
  NOT EXISTS (
    SELECT 1 FROM public.blocks
    WHERE (blocker_id = auth.uid() AND blocked_id = echos.user_id)
    OR (blocker_id = echos.user_id AND blocked_id = auth.uid())
  )
);

-- 3. HARDEN COMMENTS SELECT POLICY
DROP POLICY IF EXISTS "Comments visibility with blocks" ON public.echo_comments;
DROP POLICY IF EXISTS "Public read likes/comments" ON public.echo_comments;

CREATE POLICY "Comments visibility for safe discovery"
ON public.echo_comments
FOR SELECT
TO authenticated
USING (
  -- Users can see comments on echos they can see
  EXISTS (
    SELECT 1 FROM public.echos
    WHERE id = echo_comments.echo_id
  )
  AND
  -- AND no direct block with the commenter
  NOT EXISTS (
    SELECT 1 FROM public.blocks
    WHERE (blocker_id = auth.uid() AND blocked_id = echo_comments.user_id)
    OR (blocker_id = echo_comments.user_id AND blocked_id = auth.uid())
  )
);

-- 4. HARDEN REACTIONS (LIKES) SELECT POLICY
DROP POLICY IF EXISTS "Likes visibility with blocks" ON public.echo_reactions;

CREATE POLICY "Reactions visibility for safe discovery"
ON public.echo_reactions
FOR SELECT
TO authenticated
USING (
  EXISTS (
    SELECT 1 FROM public.echos
    WHERE id = echo_reactions.echo_id
  )
  AND
  NOT EXISTS (
    SELECT 1 FROM public.blocks
    WHERE (blocker_id = auth.uid() AND blocked_id = echo_reactions.user_id)
    OR (blocker_id = echo_reactions.user_id AND blocked_id = auth.uid())
  )
);

-- 5. RE-ENFORCE CHAT BLOCKING (Consolidated)
DROP POLICY IF EXISTS "Chat rooms visibility with blocks" ON public.chat_rooms;
CREATE POLICY "Chat rooms visibility with blocks"
ON public.chat_rooms
FOR SELECT
TO authenticated
USING (
  (auth.uid() = participant_1 OR auth.uid() = participant_2)
  AND NOT EXISTS (
    SELECT 1 FROM public.blocks
    WHERE (blocker_id = participant_1 AND blocked_id = participant_2)
    OR (blocker_id = participant_2 AND blocked_id = participant_1)
  )
);

DROP POLICY IF EXISTS "Messages visibility with blocks" ON public.messages;
CREATE POLICY "Messages visibility with blocks"
ON public.messages
FOR SELECT
TO authenticated
USING (
  EXISTS (
    SELECT 1 FROM public.chat_rooms
    WHERE id = messages.room_id
    -- This relies on the chat_rooms policy above for inheritance
  )
);

-- 6. HARDEN PROFILES SELECT POLICY
-- Prevent blocked users from discovering each other via search/direct ID
DROP POLICY IF EXISTS "Profiles are viewable by everyone" ON public.profiles;
CREATE POLICY "Profiles visibility for safe discovery"
ON public.profiles
FOR SELECT
TO authenticated
USING (
  NOT EXISTS (
    SELECT 1 FROM public.blocks
    WHERE (blocker_id = auth.uid() AND blocked_id = profiles.id)
    OR (blocker_id = profiles.id AND blocked_id = auth.uid())
  )
);

-- 7. HARDEN FOLLOWS UPDATE POLICY (Follow Requests)
DROP POLICY IF EXISTS "Users can update their own follows" ON public.follows;
CREATE POLICY "Users can accept follow requests"
ON public.follows
FOR UPDATE
TO authenticated
USING (auth.uid() = following_id)
WITH CHECK (auth.uid() = following_id);

-- 7. INDEXES FOR PRIVACY PERFORMANCE
CREATE INDEX IF NOT EXISTS idx_profiles_is_private ON public.profiles(is_private);
CREATE INDEX IF NOT EXISTS idx_follows_following_status ON public.follows(following_id, status);
