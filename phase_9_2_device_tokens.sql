-- ==========================================
-- ECHO Phase 9.2: Push Token Infrastructure
-- ==========================================

-- 1. Create device_tokens table
CREATE TABLE IF NOT EXISTS device_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    token TEXT NOT NULL UNIQUE,
    platform TEXT NOT NULL, -- e.g., 'ANDROID'
    created_at TIMESTAMPTZ DEFAULT now(),
    updated_at TIMESTAMPTZ DEFAULT now()
);

-- 2. Enable RLS
ALTER TABLE device_tokens ENABLE ROW LEVEL SECURITY;

-- 3. RLS Policies
-- Users can manage their own tokens.

-- SELECT: Users can only see their own tokens
DROP POLICY IF EXISTS "Users view own tokens" ON device_tokens;
CREATE POLICY "Users view own tokens"
ON device_tokens FOR SELECT
TO authenticated
USING (user_id = auth.uid());

-- INSERT: Users can only insert tokens for themselves
DROP POLICY IF EXISTS "Users insert own tokens" ON device_tokens;
CREATE POLICY "Users insert own tokens"
ON device_tokens FOR INSERT
TO authenticated
WITH CHECK (user_id = auth.uid());

-- UPDATE: Users can only update their own tokens
DROP POLICY IF EXISTS "Users update own tokens" ON device_tokens;
CREATE POLICY "Users update own tokens"
ON device_tokens FOR UPDATE
TO authenticated
USING (user_id = auth.uid())
WITH CHECK (user_id = auth.uid());

-- DELETE: Users can only delete their own tokens
DROP POLICY IF EXISTS "Users delete own tokens" ON device_tokens;
CREATE POLICY "Users delete own tokens"
ON device_tokens FOR DELETE
TO authenticated
USING (user_id = auth.uid());

-- 4. Indexes
CREATE INDEX IF NOT EXISTS idx_device_tokens_user_id ON device_tokens(user_id);
CREATE INDEX IF NOT EXISTS idx_device_tokens_token ON device_tokens(token);

-- 5. Trigger for updated_at
CREATE OR REPLACE FUNCTION update_device_tokens_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tr_update_device_tokens_updated_at ON device_tokens;
CREATE TRIGGER tr_update_device_tokens_updated_at
BEFORE UPDATE ON device_tokens
FOR EACH ROW
EXECUTE FUNCTION update_device_tokens_updated_at();
