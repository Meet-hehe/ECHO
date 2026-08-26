-- Next-Generation Music System Migration

-- Saved Music Table
CREATE TABLE IF NOT EXISTS public.saved_music (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE NOT NULL,
    track_id TEXT NOT NULL,
    provider TEXT NOT NULL,
    title TEXT NOT NULL,
    artist TEXT NOT NULL,
    artwork_url TEXT,
    audio_reference TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    UNIQUE(user_id, track_id, provider)
);

-- Enable RLS for saved_music
ALTER TABLE public.saved_music ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users can manage their own saved music"
    ON public.saved_music
    FOR ALL
    TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- Music Interactions Table
CREATE TABLE IF NOT EXISTS public.music_interactions (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE NOT NULL,
    track_id TEXT NOT NULL,
    provider TEXT NOT NULL,
    action TEXT NOT NULL,
    timestamp TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

-- Enable RLS for music_interactions
ALTER TABLE public.music_interactions ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users can create their own interactions"
    ON public.music_interactions
    FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Users can view their own interactions"
    ON public.music_interactions
    FOR SELECT
    TO authenticated
    USING (auth.uid() = user_id);

-- Recently Used Music Table (Optimized for quick retrieval)
CREATE TABLE IF NOT EXISTS public.recent_music (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE NOT NULL,
    track_id TEXT NOT NULL,
    provider TEXT NOT NULL,
    title TEXT NOT NULL,
    artist TEXT NOT NULL,
    artwork_url TEXT,
    audio_reference TEXT,
    last_used_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    UNIQUE(user_id, track_id, provider)
);

-- Enable RLS for recent_music
ALTER TABLE public.recent_music ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users can manage their own recent music"
    ON public.recent_music
    FOR ALL
    TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);
