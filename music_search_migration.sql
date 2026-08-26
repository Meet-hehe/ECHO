-- Migration to support Music Search and Clip Selection
ALTER TABLE public.echos
ADD COLUMN IF NOT EXISTS music_source_type TEXT,
ADD COLUMN IF NOT EXISTS music_provider TEXT,
ADD COLUMN IF NOT EXISTS music_track_id TEXT,
ADD COLUMN IF NOT EXISTS music_artwork_url TEXT,
ADD COLUMN IF NOT EXISTS music_clip_start_ms BIGINT,
ADD COLUMN IF NOT EXISTS music_clip_end_ms BIGINT;

-- Add comments for clarity
COMMENT ON COLUMN public.echos.music_source_type IS 'Source of the music: LOCAL or SEARCH';
COMMENT ON COLUMN public.echos.music_provider IS 'Provider name, e.g., ITUNES';
COMMENT ON COLUMN public.echos.music_clip_start_ms IS 'Start time of the music clip in milliseconds';
COMMENT ON COLUMN public.echos.music_clip_end_ms IS 'End time of the music clip in milliseconds';
