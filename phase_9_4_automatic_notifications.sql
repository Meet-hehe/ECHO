-- ==========================================
-- ECHO Phase 9.4: Automatic Notifications (pg_net + apikey)
-- ==========================================

-- 1. Enable pg_net
CREATE EXTENSION IF NOT EXISTS pg_net;

-- 2. Add Location Tracking to Profiles
ALTER TABLE public.profiles
ADD COLUMN IF NOT EXISTS last_latitude DOUBLE PRECISION,
ADD COLUMN IF NOT EXISTS last_longitude DOUBLE PRECISION,
ADD COLUMN IF NOT EXISTS last_location_updated_at TIMESTAMPTZ;

-- 3. Corrected Notification Trigger
-- This version uses the 'apikey' header and retrieves it from vault.decrypted_secrets
CREATE OR REPLACE FUNCTION public.fn_notify_nearby_echo()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_payload jsonb;
  v_api_key text;
BEGIN
  -- Retrieve API key safely from vault
  -- We use the name 'echo_service_role_key'
  SELECT decrypted_secret INTO v_api_key
  FROM vault.decrypted_secrets
  WHERE name = 'echo_service_role_key'
  LIMIT 1;

  IF v_api_key IS NOT NULL AND v_api_key != '' THEN
    v_payload := jsonb_build_object(
      'type', 'INSERT',
      'table', 'echos',
      'record', to_jsonb(NEW)
    );

    PERFORM net.http_post(
      url := 'https://rbiuazpuogmtwquwoijv.supabase.co/functions/v1/send-push-notification',
      headers := jsonb_build_object(
        'Content-Type', 'application/json',
        'apikey', v_api_key
      ),
      body := v_payload
    );
  END IF;

  RETURN NEW;
EXCEPTION WHEN OTHERS THEN
  -- Safeguard: Ensure notification failures never block the main Echo insert
  RAISE WARNING 'Push notification trigger failed: %', SQLERRM;
  RETURN NEW;
END;
$$;

-- 4. Re-create Trigger
DROP TRIGGER IF EXISTS tr_notify_nearby_echo ON public.echos;
CREATE TRIGGER tr_notify_nearby_echo
AFTER INSERT ON public.echos
FOR EACH ROW
EXECUTE FUNCTION public.fn_notify_nearby_echo();

-- 5. Access Control
-- Function get_nearby_notification_recipients was created in a previous step,
-- ensuring it remains restricted to service_role.
REVOKE ALL ON FUNCTION public.get_nearby_notification_recipients(UUID, DOUBLE PRECISION, DOUBLE PRECISION, FLOAT) FROM public;
GRANT EXECUTE ON FUNCTION public.get_nearby_notification_recipients(UUID, DOUBLE PRECISION, DOUBLE PRECISION, FLOAT) TO service_role;
