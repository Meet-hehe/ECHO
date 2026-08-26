-- Add music_url column to echoes table for real audio playback support
ALTER TABLE public.echos
ADD COLUMN IF NOT EXISTS music_url TEXT;

-- Update RLS if necessary (usually not needed for just a new column if broad policies exist)
-- COMMENT ON COLUMN public.echos.music_url IS 'Public URL of the attached audio/music file stored in Supabase Storage.';
