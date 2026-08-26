-- ==========================================
-- ECHO Phase 25: Media Storage Protection
-- ==========================================

-- 1. Configure 'avatars' bucket limits
-- Max size: 5MB (5242880 bytes)
-- Allowed types: image/jpeg, image/png, image/webp
UPDATE storage.buckets
SET file_size_limit = 5242880,
    allowed_mime_types = ARRAY['image/jpeg', 'image/png', 'image/webp']
WHERE id = 'avatars';

-- 2. Configure 'echo-media' bucket limits
-- We use the largest limit (Video: 25MB = 26214400 bytes) at the bucket level
-- and enforce specific Image (10MB) vs Video (25MB) limits in the Android client.
-- Allowed types: images and videos
UPDATE storage.buckets
SET file_size_limit = 26214400,
    allowed_mime_types = ARRAY[
        'image/jpeg', 'image/png', 'image/webp',
        'video/mp4', 'video/webm', 'video/quicktime',
        'audio/mpeg', 'audio/wav', 'audio/mp4', 'audio/aac', 'audio/x-m4a'
    ]
WHERE id = 'echo-media';

-- Note: Supabase Storage RLS continues to protect user folder paths.
-- These limits provide an additional layer of protection against malicious/accidental large uploads.
