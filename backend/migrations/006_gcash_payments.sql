-- GCash payment support (Direct manual reference mode + automated PayMongo Checkout).

ALTER TABLE platform_settings
  ADD COLUMN gcash_enabled       boolean NOT NULL DEFAULT true,
  ADD COLUMN gcash_account_name  text CHECK (length(gcash_account_name) <= 120),
  ADD COLUMN gcash_mobile_number text CHECK (gcash_mobile_number ~ '^09[0-9]{9}$');

ALTER TABLE payments
  ADD COLUMN provider            text CHECK (provider IN ('DIRECT', 'PAYMONGO')),
  ADD COLUMN reference_number    text CHECK (length(reference_number) <= 80),
  ADD COLUMN checkout_url        text CHECK (length(checkout_url) <= 500),
  ADD COLUMN provider_session_id text UNIQUE;

-- Allow collected_by to be NULL when an automated webhook (PayMongo) confirms payment.
ALTER TABLE payments DROP CONSTRAINT payments_collected_fields;
ALTER TABLE payments ADD CONSTRAINT payments_collected_fields CHECK (
  (status = 'COLLECTED') = (collected_at IS NOT NULL AND collected_amount_centavos IS NOT NULL)
);
