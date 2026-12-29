-- Kuhadala signature local features:
-- 1. Hapit / Quick Stop (+₱15 add-on)
-- 2. Padala sa Balay (Send to Family / Gift mode)
-- 3. Suki Card (5 delivered orders = Free 6th delivery)

ALTER TABLE orders
  ADD COLUMN IF NOT EXISTS quick_stop_note TEXT,
  ADD COLUMN IF NOT EXISTS quick_stop_fee_centavos INT NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS is_gift BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN IF NOT EXISTS gift_sender_name TEXT,
  ADD COLUMN IF NOT EXISTS gift_message TEXT,
  ADD COLUMN IF NOT EXISTS suki_free_delivery BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE customer_profiles
  ADD COLUMN IF NOT EXISTS suki_stamps SMALLINT NOT NULL DEFAULT 0 CHECK (suki_stamps BETWEEN 0 AND 5);
