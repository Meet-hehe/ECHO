-- 1. Ensure bucket exists and is public
INSERT INTO storage.buckets (id, name, public)
VALUES ('avatars', 'avatars', true)
ON CONFLICT (id) DO UPDATE SET public = true;

-- 2. Enable RLS
ALTER TABLE storage.objects ENABLE ROW LEVEL SECURITY;

-- 3. Clear existing
DROP POLICY IF EXISTS "Public Avatar Read Access" ON storage.objects;
DROP POLICY IF EXISTS "User Avatar Insert Access" ON storage.objects;
DROP POLICY IF EXISTS "User Avatar Update Access" ON storage.objects;
DROP POLICY IF EXISTS "User Avatar Delete Access" ON storage.objects;

-- 4. Select: Anyone can read from avatars bucket
CREATE POLICY "Public Avatar Read Access"
ON storage.objects FOR SELECT
USING (bucket_id = 'avatars');

-- 5. Insert: Authenticated user can upload to their folder
CREATE POLICY "User Avatar Insert Access"
ON storage.objects FOR INSERT
TO authenticated
WITH CHECK (
    bucket_id = 'avatars'
    AND (string_to_array(name, '/'))[1] = auth.uid()::text
);

-- 6. Update: Authenticated user can update their folder
CREATE POLICY "User Avatar Update Access"
ON storage.objects FOR UPDATE
TO authenticated
USING (
    bucket_id = 'avatars'
    AND (string_to_array(name, '/'))[1] = auth.uid()::text
)
WITH CHECK (
    bucket_id = 'avatars'
    AND (string_to_array(name, '/'))[1] = auth.uid()::text
);

-- 7. Delete: Authenticated user can delete their folder
CREATE POLICY "User Avatar Delete Access"
ON storage.objects FOR DELETE
TO authenticated
USING (
    bucket_id = 'avatars'
    AND (string_to_array(name, '/'))[1] = auth.uid()::text
);
