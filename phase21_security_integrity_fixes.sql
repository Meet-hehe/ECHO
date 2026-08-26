-- ==========================================
-- ECHO Phase 21: Final Security & Integrity
-- ==========================================

-- 1. HARDEN ECHOS INSERT POLICY
-- Ensure users can only create echos for themselves.
DROP POLICY IF EXISTS "Users can insert own echoes" ON public.echos;
CREATE POLICY "Users can insert own echoes"
ON public.echos FOR INSERT
TO authenticated
WITH CHECK (auth.uid() = user_id);

-- 2. DATA INTEGRITY: CONTENT LENGTH LIMITS
-- Prevent database bloat and malicious large payloads.

-- Messages
ALTER TABLE public.messages
DROP CONSTRAINT IF EXISTS content_max_length,
ADD CONSTRAINT content_max_length CHECK (length(content) <= 5000);

-- Profile Bio
ALTER TABLE public.profiles
DROP CONSTRAINT IF EXISTS bio_max_length,
ADD CONSTRAINT bio_max_length CHECK (length(bio) <= 1000);

-- Profile Display Name
ALTER TABLE public.profiles
DROP CONSTRAINT IF EXISTS display_name_length,
ADD CONSTRAINT display_name_length CHECK (length(display_name) >= 1 AND length(display_name) <= 50);

-- 3. HARDEN STORAGE ACCESS (echo-media)
-- Policies for the echo-media bucket.

DROP POLICY IF EXISTS "Users can upload their own media" ON storage.objects;
CREATE POLICY "Users can upload their own media"
ON storage.objects FOR INSERT
TO authenticated
WITH CHECK (
    bucket_id = 'echo-media'
    AND (storage.foldername(name))[1] = auth.uid()::text
);

DROP POLICY IF EXISTS "Users can update their own media" ON storage.objects;
CREATE POLICY "Users can update their own media"
ON storage.objects FOR UPDATE
TO authenticated
USING (
    bucket_id = 'echo-media'
    AND (storage.foldername(name))[1] = auth.uid()::text
)
WITH CHECK (
    bucket_id = 'echo-media'
    AND (storage.foldername(name))[1] = auth.uid()::text
);

-- 4. HARDEN STORAGE SELECT (Safe Media Access)
-- Only allow reading media if it's from a public bucket.
-- Avatars are already public.
-- echo-media should generally be public if the app uses direct URLs,
-- but we enforce the bucket ID.
DROP POLICY IF EXISTS "Public echo media access" ON storage.objects;
CREATE POLICY "Public echo media access"
ON storage.objects FOR SELECT
USING (bucket_id = 'echo-media' OR bucket_id = 'avatars');

-- 5. FINAL AUDIT ON REPORTS
-- Ensure reports are never visible to the public or even other regular users.
-- Only the reporter can see their own report.
DROP POLICY IF EXISTS "Users can view their own reports" ON public.reports;
CREATE POLICY "Users can view their own reports"
ON public.reports FOR SELECT
TO authenticated
USING (auth.uid() = reporter_id);
