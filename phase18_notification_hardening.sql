-- ==========================================
-- ECHO Phase 18: Notification Hardening
-- ==========================================

-- 1. Add unique constraint to prevent duplicate notification spam for the same event
-- This handles cases like rapid like/unlike or multiple push attempts for one event.
-- We only allow one unread notification of a specific type per target object.
-- Note: MESSAGE type usually allows multiple, so we exclude it or add a timestamp/id logic.
ALTER TABLE public.notifications
ADD CONSTRAINT unique_active_activity_notification
UNIQUE (recipient_id, actor_id, type, echo_id, comment_id)
WHERE (is_read = false AND type <> 'MESSAGE');

-- 2. Ensure device_tokens are cleaned up on user deletion (already handled by references)
-- But let's add a function to cleanup old tokens (> 30 days) to keep the table lean.
CREATE OR REPLACE FUNCTION public.cleanup_stale_device_tokens()
RETURNS void AS $$
BEGIN
    DELETE FROM public.device_tokens
    WHERE updated_at < now() - interval '30 days';
END;
$$ LANGUAGE plpgsql;

-- 3. Audit RLS on device_tokens (Ensure one user can't spam tokens for others)
-- Already handled by auth.uid() check in previous phases.

-- 4. Harden Notification SELECT policy to include Actor Profiles
-- (Joined data is usually allowed if the user can see the profile, but RLS on profiles handles this)
