-- Comprehensive Migration to fix missing music columns in echos table
ALTER TABLE public.echos
ADD COLUMN IF NOT EXISTS music_track_id TEXT,
ADD COLUMN IF NOT EXISTS music_provider TEXT,
ADD COLUMN IF NOT EXISTS music_title TEXT,
ADD COLUMN IF NOT EXISTS music_artist TEXT,
ADD COLUMN IF NOT EXISTS music_artwork_url TEXT,
ADD COLUMN IF NOT EXISTS music_url TEXT,
ADD COLUMN IF NOT EXISTS music_source_type TEXT,
ADD COLUMN IF NOT EXISTS music_clip_start_ms BIGINT,
ADD COLUMN IF NOT EXISTS music_clip_end_ms BIGINT;

-- Add comments for documentation
COMMENT ON COLUMN public.echos.music_track_id IS 'ID of the track from the provider';
COMMENT ON COLUMN public.echos.music_provider IS 'Music provider name (e.g., ITUNES, LOCAL)';
COMMENT ON COLUMN public.echos.music_title IS 'Title of the selected song';
COMMENT ON COLUMN public.echos.music_artist IS 'Artist of the selected song';
COMMENT ON COLUMN public.echos.music_artwork_url IS 'High-resolution artwork URL';
COMMENT ON COLUMN public.echos.music_url IS 'Playable audio stream or file URL';
COMMENT ON COLUMN public.echos.music_source_type IS 'SEARCH or LOCAL';
COMMENT ON COLUMN public.echos.music_clip_start_ms IS 'Clip start offset in milliseconds';
COMMENT ON COLUMN public.echos.music_clip_end_ms IS 'Clip end offset in milliseconds';
