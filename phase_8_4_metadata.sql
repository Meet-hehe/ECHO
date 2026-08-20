-- ==========================================
-- ECHO Phase 8.4: Rich Media Metadata
-- ==========================================

-- 1. Add Metadata Columns to echos table
ALTER TABLE echos
ADD COLUMN IF NOT EXISTS media_width INTEGER,
ADD COLUMN IF NOT EXISTS media_height INTEGER,
ADD COLUMN IF NOT EXISTS media_duration_ms BIGINT,
ADD COLUMN IF NOT EXISTS media_size_bytes BIGINT,
ADD COLUMN IF NOT EXISTS media_mime_type TEXT;

-- 2. Explanation
-- These columns are nullable to ensure backward compatibility with existing Echos.
-- media_width: Width of image/video in pixels.
-- media_height: Height of image/video in pixels.
-- media_duration_ms: Duration of video in milliseconds (null for images).
-- media_size_bytes: Final uploaded file size in bytes.
-- media_mime_type: The MIME type of the uploaded file (e.g., image/jpeg, video/mp4).
