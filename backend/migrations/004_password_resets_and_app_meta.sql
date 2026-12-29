-- Self-service password reset codes + public app config (support contact & APK update metadata).

CREATE TABLE password_reset_codes (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  code_hash  text NOT NULL,
  expires_at timestamptz NOT NULL,
  used_at    timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX password_reset_codes_user_idx ON password_reset_codes (user_id, created_at DESC);

ALTER TABLE platform_settings
  ADD COLUMN support_phone               text CHECK (support_phone ~ '^09[0-9]{9}$'),
  ADD COLUMN support_facebook_url        text CHECK (length(support_facebook_url) <= 300),
  ADD COLUMN latest_android_version_code integer NOT NULL DEFAULT 1 CHECK (latest_android_version_code >= 1),
  ADD COLUMN android_download_url        text CHECK (length(android_download_url) <= 500);
