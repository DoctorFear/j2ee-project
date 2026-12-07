UPDATE tickets
SET is_boarded = FALSE, boarded_at = NULL, boarded_by = NULL
WHERE status = 'CANCELLED'
  AND (is_boarded = TRUE OR boarded_at IS NOT NULL OR boarded_by IS NOT NULL);
