-- ==========================================
-- ECHO Phase 10.3: Comment Visibility Fix
-- ==========================================

-- 1. Drop existing SELECT policies on echo_comments to ensure a clean slate
-- We remove all previous attempts to define SELECT access.
DROP POLICY IF EXISTS "Users can view comments" ON public.echo_comments;
DROP POLICY IF EXISTS "Users can view comments if they can see the Echo" ON public.echo_comments;
DROP POLICY IF EXISTS "Comments visibility with blocks" ON public.echo_comments;
DROP POLICY IF EXISTS "Comment access policy" ON public.echo_comments;

-- 2. Create a single, consolidated secure SELECT policy
-- This policy ensures comment visibility matches Echo visibility AND author blocking.
-- Model: User can see parent Echo AND User is not blocked by/blocking the comment author.
CREATE POLICY "Comment visibility consolidated" ON public.echo_comments
FOR SELECT TO authenticated
USING (
    -- Gate 1: Parent Echo Visibility
    -- Reuse the Echo visibility rule: The user must be allowed to see the parent Echo (Not blocked by/blocking owner).
    EXISTS (
        SELECT 1 FROM public.echos e
        WHERE e.id = echo_comments.echo_id
        AND NOT EXISTS (
            SELECT 1 FROM public.blocks b
            WHERE (b.blocker_id = auth.uid() AND b.blocked_id = e.user_id)
            OR (b.blocker_id = e.user_id AND b.blocked_id = auth.uid())
        )
    )
    AND
    -- Gate 2: Comment Author Blocking
    -- The user must not have a direct block relationship with the comment author.
    NOT EXISTS (
        SELECT 1 FROM public.blocks b
        WHERE (b.blocker_id = auth.uid() AND b.blocked_id = echo_comments.user_id)
        OR (b.blocker_id = echo_comments.user_id AND b.blocked_id = auth.uid())
    )
);

-- Note: INSERT, UPDATE, and DELETE policies are NOT modified by this migration.
-- They remain as defined in Phase 10.1 and 10.3 Fixes.
