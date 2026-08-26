-- ==========================================
-- ECHO Phase 10.3 Fixes: Notifications & Deletion
-- ==========================================

-- 1. Update echo_comments DELETE policy
-- Allow the comment author OR the Echo owner to delete a comment.
DROP POLICY IF EXISTS "Users can delete own comment" ON public.echo_comments;
CREATE POLICY "Users can delete own comment or if Echo owner" ON public.echo_comments
FOR DELETE TO authenticated
USING (
    user_id = auth.uid()
    OR
    EXISTS (
        SELECT 1 FROM public.echos e
        WHERE e.id = echo_comments.echo_id AND e.user_id = auth.uid()
    )
);

-- 2. Secure Trigger Function for Social Notifications
-- Handles both Activity Feed records and Push Notification triggers.
CREATE OR REPLACE FUNCTION public.fn_on_comment_inserted()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_recipient_id UUID;
  v_actor_name TEXT;
  v_echo_id UUID;
  v_api_key TEXT;
BEGIN
  -- 1. Identify recipient (Echo owner)
  SELECT user_id INTO v_recipient_id FROM public.echos WHERE id = NEW.echo_id;
  v_echo_id := NEW.echo_id;

  -- 2. Skip if user is commenting on their own Echo
  IF v_recipient_id = NEW.user_id THEN
    RETURN NEW;
  END IF;

  -- 3. Get Actor details for the notification content
  SELECT COALESCE(display_name, username, 'Someone') INTO v_actor_name
  FROM public.profiles
  WHERE id = NEW.user_id;

  -- 4. Create Activity Feed Notification
  -- This ensures the notification appears in the app's Activity screen.
  INSERT INTO public.notifications (
    recipient_id,
    actor_id,
    type,
    echo_id,
    comment_id,
    title,
    body,
    is_read
  ) VALUES (
    v_recipient_id,
    NEW.user_id,
    'COMMENT', -- Matches NotificationType.COMMENT enum in Kotlin
    v_echo_id,
    NEW.id,
    'New Comment',
    v_actor_name || ' commented on your Echo',
    false
  );

  -- 5. Trigger Push Notification via existing pg_net infrastructure
  -- We reuse the existing Edge Function by passing the recipient's user_id.
  SELECT decrypted_secret INTO v_api_key
  FROM vault.decrypted_secrets
  WHERE name = 'echo_service_role_key'
  LIMIT 1;

  IF v_api_key IS NOT NULL AND v_api_key != '' THEN
    PERFORM net.http_post(
      url := 'https://rbiuazpuogmtwquwoijv.supabase.co/functions/v1/send-push-notification',
      headers := jsonb_build_object(
        'Content-Type', 'application/json',
        'apikey', v_api_key
      ),
      body := jsonb_build_object(
        'user_id', v_recipient_id,
        'title', 'New Comment',
        'body', v_actor_name || ' commented on your Echo',
        'data', jsonb_build_object(
          'type', 'new_comment',
          'echo_id', v_echo_id,
          'comment_id', NEW.id
        )
      )
    );
  END IF;

  RETURN NEW;
EXCEPTION WHEN OTHERS THEN
  -- Isolating failure: ensure core comment logic is not affected by notification errors
  RAISE WARNING 'Social notification failed: %', SQLERRM;
  RETURN NEW;
END;
$$;

-- 3. Attach Trigger
DROP TRIGGER IF EXISTS tr_on_comment_inserted ON public.echo_comments;
CREATE TRIGGER tr_on_comment_inserted
AFTER INSERT ON public.echo_comments
FOR EACH ROW
EXECUTE FUNCTION public.fn_on_comment_inserted();
