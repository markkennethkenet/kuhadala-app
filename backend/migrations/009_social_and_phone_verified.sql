-- Track social login provider and whether the user's mobile number is OTP-verified.
ALTER TABLE users
  ADD COLUMN IF NOT EXISTS auth_provider TEXT NOT NULL DEFAULT 'EMAIL',
  ADD COLUMN IF NOT EXISTS provider_subject TEXT,
  ADD COLUMN IF NOT EXISTS phone_verified BOOLEAN NOT NULL DEFAULT FALSE;

-- Existing accounts with a phone number are considered verified so demo/staff logins aren't blocked.
UPDATE users SET phone_verified = TRUE WHERE phone IS NOT NULL AND phone <> '';
