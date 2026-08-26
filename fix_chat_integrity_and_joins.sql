-- 1. Explicitly link chat_rooms to public.profiles instead of auth.users
-- This ensures PostGREST joins work reliably.
ALTER TABLE public.chat_rooms
DROP CONSTRAINT IF EXISTS chat_rooms_participant_1_fkey,
DROP CONSTRAINT IF EXISTS chat_rooms_participant_2_fkey;

ALTER TABLE public.chat_rooms
ADD CONSTRAINT chat_rooms_participant_1_fkey FOREIGN KEY (participant_1) REFERENCES public.profiles(id) ON DELETE CASCADE,
ADD CONSTRAINT chat_rooms_participant_2_fkey FOREIGN KEY (participant_2) REFERENCES public.profiles(id) ON DELETE CASCADE;

-- 2. Explicitly link messages to public.profiles for the sender
ALTER TABLE public.messages
DROP CONSTRAINT IF EXISTS messages_sender_id_fkey,
ADD CONSTRAINT messages_sender_id_fkey FOREIGN KEY (sender_id) REFERENCES public.profiles(id) ON DELETE CASCADE;

-- 3. Add a check to ensure participant_1 < participant_2 for deterministic 1-to-1 rooms
-- This is already enforced in application logic, but DB level helps prevent race conditions.
-- We can't easily enforce string comparison in a CHECK constraint across all locales,
-- but a simple UNIQUE(participant_1, participant_2) already exists.

-- 4. Ensure RLS for profiles allows participants to see each other
-- The existing "Profiles visibility for safe discovery" already allows this unless blocked.

-- 5. Performance: Ensure last_message_at has an index for sorting the inbox
CREATE INDEX IF NOT EXISTS idx_chat_rooms_last_message_at ON public.chat_rooms(last_message_at DESC);
