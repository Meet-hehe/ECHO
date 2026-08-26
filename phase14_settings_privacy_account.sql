-- 1. Update profiles table with new settings
ALTER TABLE public.profiles
ADD COLUMN IF NOT EXISTS is_private boolean DEFAULT false NOT NULL,
ADD COLUMN IF NOT EXISTS notification_prefs jsonb DEFAULT '{"likes": true, "comments": true, "follows": true, "messages": true}'::jsonb NOT NULL;

-- 2. Update follows table to support requests
-- We'll use a status column: 'pending' or 'accepted'
ALTER TABLE public.follows
ADD COLUMN IF NOT EXISTS status text DEFAULT 'accepted' NOT NULL;

-- 3. Ensure blocks table has proper RLS and policies
CREATE TABLE IF NOT EXISTS public.blocks (
    id uuid DEFAULT gen_random_uuid() PRIMARY KEY,
    blocker_id uuid REFERENCES auth.users(id) NOT NULL,
    blocked_id uuid REFERENCES auth.users(id) NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    UNIQUE(blocker_id, blocked_id),
    CONSTRAINT no_self_block CHECK (blocker_id <> blocked_id)
);

ALTER TABLE public.blocks ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users can view their own blocks" ON public.blocks;
CREATE POLICY "Users can view their own blocks"
ON public.blocks FOR SELECT
TO authenticated
USING (auth.uid() = blocker_id);

DROP POLICY IF EXISTS "Users can create their own blocks" ON public.blocks;
CREATE POLICY "Users can create their own blocks"
ON public.blocks FOR INSERT
TO authenticated
WITH CHECK (auth.uid() = blocker_id);

DROP POLICY IF EXISTS "Users can delete their own blocks" ON public.blocks;
CREATE POLICY "Users can delete their own blocks"
ON public.blocks FOR DELETE
TO authenticated
USING (auth.uid() = blocker_id);

-- 4. Update follows policies to respect private accounts
-- Only 'accepted' follows should be visible to public or followers
DROP POLICY IF EXISTS "Follows are viewable by everyone" ON public.follows;
CREATE POLICY "Follows are viewable by everyone"
ON public.follows FOR SELECT
USING (status = 'accepted' OR auth.uid() = follower_id OR auth.uid() = following_id);

-- 5. Add indexes for new columns
CREATE INDEX IF NOT EXISTS follows_status_idx ON public.follows(status);
CREATE INDEX IF NOT EXISTS profiles_is_private_idx ON public.profiles(is_private);

-- 6. Cascading Deletes for Account Management
-- Ensure that when a user profile is deleted, all their data is removed.
-- Note: 'auth.users' deletion is handled by Supabase, but we should handle public schema.
ALTER TABLE public.echos DROP CONSTRAINT IF EXISTS echos_user_id_fkey, ADD CONSTRAINT echos_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.echo_comments DROP CONSTRAINT IF EXISTS echo_comments_user_id_fkey, ADD CONSTRAINT echo_comments_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.echo_reactions DROP CONSTRAINT IF EXISTS echo_reactions_user_id_fkey, ADD CONSTRAINT echo_reactions_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.follows DROP CONSTRAINT IF EXISTS follows_follower_id_fkey, ADD CONSTRAINT follows_follower_id_fkey FOREIGN KEY (follower_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.follows DROP CONSTRAINT IF EXISTS follows_following_id_fkey, ADD CONSTRAINT follows_following_id_fkey FOREIGN KEY (following_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.blocks DROP CONSTRAINT IF EXISTS blocks_blocker_id_fkey, ADD CONSTRAINT blocks_blocker_id_fkey FOREIGN KEY (blocker_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.blocks DROP CONSTRAINT IF EXISTS blocks_blocked_id_fkey, ADD CONSTRAINT blocks_blocked_id_fkey FOREIGN KEY (blocked_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.notifications DROP CONSTRAINT IF EXISTS notifications_recipient_id_fkey, ADD CONSTRAINT notifications_recipient_id_fkey FOREIGN KEY (recipient_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
ALTER TABLE public.notifications DROP CONSTRAINT IF EXISTS notifications_actor_id_fkey, ADD CONSTRAINT notifications_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.profiles(id) ON DELETE CASCADE;
