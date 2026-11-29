-- Restrict direct access to expenses to authenticated users.
REVOKE ALL PRIVILEGES
ON TABLE public.expenses
FROM anon;

-- Prevent duplicate destinations on the same trip and day.
CREATE UNIQUE INDEX IF NOT EXISTS
trip_activities_unique_destination_per_day_idx
ON public.trip_activities (
    trip_id,
    user_id,
    day_number,
    destination_id
)
WHERE destination_id IS NOT NULL;