-- 1. Ensure the reports table exists with robust structure
CREATE TABLE IF NOT EXISTS public.reports (
    id uuid DEFAULT gen_random_uuid() PRIMARY KEY,
    reporter_id uuid REFERENCES auth.users(id) NOT NULL,
    target_id uuid NOT NULL, -- Can be Echo ID, Comment ID, or User ID
    target_type text NOT NULL, -- 'ECHO', 'COMMENT', 'USER'
    reason text NOT NULL,
    content_snapshot text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,

    -- Unique constraint to prevent duplicate reports (reporter can report a target once)
    UNIQUE(reporter_id, target_id, target_type),

    -- Constraint: Cannot report self (where target_id is a UUID matching reporter_id)
    -- This works reliably for target_type = 'USER'.
    -- For ECHO/COMMENT, the target_id is the object ID, so we handle it in app logic.
    CONSTRAINT no_self_report_user CHECK (
        (target_type = 'USER' AND reporter_id::text <> target_id::text) OR target_type <> 'USER'
    )
);

-- 2. Enable RLS
ALTER TABLE public.reports ENABLE ROW LEVEL SECURITY;

-- 3. Clear existing policies to prevent conflicts
DROP POLICY IF EXISTS "Users can view their own reports" ON public.reports;
DROP POLICY IF EXISTS "Users can create reports" ON public.reports;

-- 4. INSERT Policy: Allow authenticated users to submit reports as themselves
CREATE POLICY "Users can create reports"
ON public.reports FOR INSERT
TO authenticated
WITH CHECK (auth.uid() = reporter_id);

-- 5. SELECT Policy: Users can only see reports they submitted
CREATE POLICY "Users can view their own reports"
ON public.reports FOR SELECT
TO authenticated
USING (auth.uid() = reporter_id);

-- 6. Add indexes for faster lookups
CREATE INDEX IF NOT EXISTS reports_reporter_id_idx ON public.reports(reporter_id);
CREATE INDEX IF NOT EXISTS reports_target_id_idx ON public.reports(target_id);
