-- ==========================================
-- ECHO Phase 10.1: Social Layer Foundation
-- ==========================================

-- 1. ECHO REACTIONS
CREATE TABLE IF NOT EXISTS public.echo_reactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    echo_id UUID NOT NULL REFERENCES public.echos(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (echo_id, user_id)
);

-- 2. ECHO COMMENTS
CREATE TABLE IF NOT EXISTS public.echo_comments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    echo_id UUID NOT NULL REFERENCES public.echos(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    content TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ,
    CONSTRAINT content_not_empty CHECK (trim(content) <> ''),
    CONSTRAINT content_max_length CHECK (length(content) <= 2000) -- Safe 2k character limit
);

-- 3. NOTIFICATIONS ENHANCEMENT
-- The 'notifications' table already exists. We add 'title' and 'body' to make it 'suitable'.
ALTER TABLE public.notifications
ADD COLUMN IF NOT EXISTS title TEXT,
ADD COLUMN IF NOT EXISTS body TEXT;

-- Update existing rows to have default values if needed
UPDATE public.notifications SET title = 'ECHO' WHERE title IS NULL;
UPDATE public.notifications SET body = '' WHERE body IS NULL;

-- Make them NOT NULL after defaults
ALTER TABLE public.notifications
ALTER COLUMN title SET NOT NULL,
ALTER COLUMN body SET NOT NULL;

-- 4. INDEXES
-- Echo Reactions
CREATE INDEX IF NOT EXISTS idx_echo_reactions_echo_id ON public.echo_reactions(echo_id);
CREATE INDEX IF NOT EXISTS idx_echo_reactions_user_id ON public.echo_reactions(user_id);

-- Echo Comments
CREATE INDEX IF NOT EXISTS idx_echo_comments_echo_id ON public.echo_comments(echo_id);
CREATE INDEX IF NOT EXISTS idx_echo_comments_user_id ON public.echo_comments(user_id);

-- Notifications
CREATE INDEX IF NOT EXISTS idx_notifications_recipient_id_created_at ON public.notifications(recipient_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_recipient_unread ON public.notifications(recipient_id) WHERE is_read = false;

-- 5. RLS - ECHO REACTIONS
ALTER TABLE public.echo_reactions ENABLE ROW LEVEL SECURITY;

-- Users can see reactions for echoes they can see (respecting blocks)
DROP POLICY IF EXISTS "Users can view reactions" ON public.echo_reactions;
CREATE POLICY "Users can view reactions" ON public.echo_reactions
FOR SELECT TO authenticated
USING (
    EXISTS (
        SELECT 1 FROM public.echos e
        WHERE e.id = echo_reactions.echo_id
    )
);

-- Users can only react for themselves
DROP POLICY IF EXISTS "Users can insert own reaction" ON public.echo_reactions;
CREATE POLICY "Users can insert own reaction" ON public.echo_reactions
FOR INSERT TO authenticated
WITH CHECK (user_id = auth.uid());

-- Users can only delete their own reaction
DROP POLICY IF EXISTS "Users can delete own reaction" ON public.echo_reactions;
CREATE POLICY "Users can delete own reaction" ON public.echo_reactions
FOR DELETE TO authenticated
USING (user_id = auth.uid());

-- 6. RLS - ECHO COMMENTS
ALTER TABLE public.echo_comments ENABLE ROW LEVEL SECURITY;

-- Users can see comments for echoes they can see
DROP POLICY IF EXISTS "Users can view comments" ON public.echo_comments;
CREATE POLICY "Users can view comments" ON public.echo_comments
FOR SELECT TO authenticated
USING (
    EXISTS (
        SELECT 1 FROM public.echos e
        WHERE e.id = echo_comments.echo_id
    )
);

-- Users can only comment for themselves
DROP POLICY IF EXISTS "Users can insert own comment" ON public.echo_comments;
CREATE POLICY "Users can insert own comment" ON public.echo_comments
FOR INSERT TO authenticated
WITH CHECK (user_id = auth.uid());

-- Users can only update their own comments
DROP POLICY IF EXISTS "Users can update own comment" ON public.echo_comments;
CREATE POLICY "Users can update own comment" ON public.echo_comments
FOR UPDATE TO authenticated
USING (user_id = auth.uid())
WITH CHECK (user_id = auth.uid());

-- Users can only delete their own comments
DROP POLICY IF EXISTS "Users can delete own comment" ON public.echo_comments;
CREATE POLICY "Users can delete own comment" ON public.echo_comments
FOR DELETE TO authenticated
USING (user_id = auth.uid());

-- 7. RLS - NOTIFICATIONS
-- Assuming table was previously enabled. If not:
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;

-- Users can only read their own notifications
DROP POLICY IF EXISTS "Users view own notifications" ON public.notifications;
CREATE POLICY "Users view own notifications" ON public.notifications
FOR SELECT TO authenticated
USING (recipient_id = auth.uid());

-- Users can only update their own notifications (to mark as read)
DROP POLICY IF EXISTS "Users update own notifications" ON public.notifications;
CREATE POLICY "Users update own notifications" ON public.notifications
FOR UPDATE TO authenticated
USING (recipient_id = auth.uid())
WITH CHECK (recipient_id = auth.uid());

-- Users can only delete their own notifications
DROP POLICY IF EXISTS "Users delete own notifications" ON public.notifications;
CREATE POLICY "Users delete own notifications" ON public.notifications
FOR DELETE TO authenticated
USING (recipient_id = auth.uid());

-- NOTE: No INSERT policy for clients. Notifications are created via server-side logic (Edge Functions/Triggers).

-- 8. TRIGGER FOR echo_comments.updated_at
CREATE OR REPLACE FUNCTION public.handle_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tr_echo_comments_updated_at ON public.echo_comments;
CREATE TRIGGER tr_echo_comments_updated_at
BEFORE UPDATE ON public.echo_comments
FOR EACH ROW
EXECUTE FUNCTION public.handle_updated_at();
