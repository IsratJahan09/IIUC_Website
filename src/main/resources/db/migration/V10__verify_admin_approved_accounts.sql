-- Admin approval is the explicit trust decision for accounts that have already become active.
-- This also unblocks accounts approved before email verification was included in the approval flow.
UPDATE users
SET email_verified = TRUE
WHERE status = 'ACTIVE'
  AND status_changed_by IS NOT NULL
  AND email_verified = FALSE;
