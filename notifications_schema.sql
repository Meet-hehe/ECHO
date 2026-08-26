-- 1. Create Notifications Table
CREATE TABLE IF NOT EXISTS public.notifications (
    id uuid DEFAULT gen_random_uuid() PRIMARY KEY,
    recipient_id uuid REFERENCES auth.users(id) NOT NULL,
    actor_id uuid REFERENCES auth.users(id) NOT NULL,
    type text NOT NULL, -- LIKE, COMMENT, FOLLOW, MESSAGE, REACTION, NEARBY_ECHO
    echo_id uuid REFERENCES public.echos(id) ON DELETE CASCADE,
    comment_id uuid REFERENCES public.echo_comments(id) ON DELETE CASCADE,
    room_id text, -- For chat notifications
    title text,
    body text,
    is_read boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

-- 2. Enable RLS
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;

-- 3. DROP existing policies
DROP POLICY IF EXISTS "Users can view their own notifications" ON public.notifications;
DROP POLICY IF EXISTS "Users can update their own notifications" ON public.notifications;
DROP POLICY IF EXISTS "System can insert notifications" ON public.notifications;

-- 4. Create Policies
CREATE POLICY "Users can view their own notifications"
ON public.notifications FOR SELECT
TO authenticated
USING (auth.uid() = recipient_id);

CREATE POLICY "Users can update their own notifications"
ON public.notifications FOR UPDATE
TO authenticated
USING (auth.uid() = recipient_id)
WITH CHECK (auth.uid() = recipient_id);

-- Anyone authenticated can insert a notification (to notify others)
-- We enforce that actor_id must be the current user
CREATE POLICY "Authenticated users can insert notifications"
ON public.notifications FOR INSERT
TO authenticated
WITH CHECK (auth.uid() = actor_id);

-- 5. Add indexes for performance
CREATE INDEX IF NOT EXISTS notifications_recipient_id_idx ON public.notifications(recipient_id);
CREATE INDEX IF NOT EXISTS notifications_created_at_idx ON public.notifications(created_at DESC);
