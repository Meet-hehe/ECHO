-- 1. Ensure chat_rooms table is robust
CREATE TABLE IF NOT EXISTS public.chat_rooms (
    id uuid DEFAULT gen_random_uuid() PRIMARY KEY,
    participant_1 uuid REFERENCES auth.users(id) NOT NULL,
    participant_2 uuid REFERENCES auth.users(id) NOT NULL,
    last_message_at timestamp with time zone DEFAULT now() NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    -- Unique constraint to prevent duplicate 1-to-1 rooms
    -- We assume participant_1 < participant_2 in application logic
    UNIQUE(participant_1, participant_2),
    CONSTRAINT no_self_chat CHECK (participant_1 <> participant_2)
);

-- 2. Ensure messages table is robust
CREATE TABLE IF NOT EXISTS public.messages (
    id uuid DEFAULT gen_random_uuid() PRIMARY KEY,
    room_id uuid REFERENCES public.chat_rooms(id) ON DELETE CASCADE NOT NULL,
    sender_id uuid REFERENCES auth.users(id) NOT NULL,
    content text NOT NULL,
    read_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

-- 3. Enable Realtime for messages
-- This is usually done in the Supabase Dashboard, but can be done via SQL
-- ALTER publication supabase_realtime ADD TABLE public.messages;

-- 4. Enable RLS
ALTER TABLE public.chat_rooms ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;

-- 5. Chat Rooms Policies
DROP POLICY IF EXISTS "Users can view their own chat rooms" ON public.chat_rooms;
CREATE POLICY "Users can view their own chat rooms"
ON public.chat_rooms FOR SELECT
TO authenticated
USING (auth.uid() = participant_1 OR auth.uid() = participant_2);

DROP POLICY IF EXISTS "Users can create chat rooms" ON public.chat_rooms;
CREATE POLICY "Users can create chat rooms"
ON public.chat_rooms FOR INSERT
TO authenticated
WITH CHECK (auth.uid() = participant_1 OR auth.uid() = participant_2);

-- 6. Messages Policies
DROP POLICY IF EXISTS "Users can view messages in their rooms" ON public.messages;
CREATE POLICY "Users can view messages in their rooms"
ON public.messages FOR SELECT
TO authenticated
USING (
    EXISTS (
        SELECT 1 FROM public.chat_rooms
        WHERE id = messages.room_id
        AND (participant_1 = auth.uid() OR participant_2 = auth.uid())
    )
);

DROP POLICY IF EXISTS "Users can send messages to their rooms" ON public.messages;
CREATE POLICY "Users can send messages to their rooms"
ON public.messages FOR INSERT
TO authenticated
WITH CHECK (
    sender_id = auth.uid()
    AND EXISTS (
        SELECT 1 FROM public.chat_rooms
        WHERE id = messages.room_id
        AND (participant_1 = auth.uid() OR participant_2 = auth.uid())
    )
);

DROP POLICY IF EXISTS "Users can mark messages as read" ON public.messages;
CREATE POLICY "Users can mark messages as read"
ON public.messages FOR UPDATE
TO authenticated
USING (
    EXISTS (
        SELECT 1 FROM public.chat_rooms
        WHERE id = messages.room_id
        AND (participant_1 = auth.uid() OR participant_2 = auth.uid())
    )
)
WITH CHECK (
    EXISTS (
        SELECT 1 FROM public.chat_rooms
        WHERE id = messages.room_id
        AND (participant_1 = auth.uid() OR participant_2 = auth.uid())
    )
);

-- 7. Trigger to update last_message_at in chat_rooms
CREATE OR REPLACE FUNCTION public.update_last_message_at()
RETURNS TRIGGER AS $$
BEGIN
    UPDATE public.chat_rooms
    SET last_message_at = NEW.created_at
    WHERE id = NEW.room_id;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS on_message_inserted ON public.messages;
CREATE TRIGGER on_message_inserted
AFTER INSERT ON public.messages
FOR EACH ROW EXECUTE FUNCTION public.update_last_message_at();

-- 8. Indexes for performance
CREATE INDEX IF NOT EXISTS chat_rooms_participant_1_idx ON public.chat_rooms(participant_1);
CREATE INDEX IF NOT EXISTS chat_rooms_participant_2_idx ON public.chat_rooms(participant_2);
CREATE INDEX IF NOT EXISTS messages_room_id_idx ON public.messages(room_id);
CREATE INDEX IF NOT EXISTS messages_created_at_idx ON public.messages(created_at DESC);
