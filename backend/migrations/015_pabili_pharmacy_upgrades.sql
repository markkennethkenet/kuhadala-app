-- Pabili / Pasabuy upgrades (Pharmacy / Medicine support):
-- 1. Category (PHARMACY, PALENGKE, GROCERY, FOOD, OTHER)
-- 2. Out-of-stock substitution preference (CALL_ME, ALLOW_SUBSTITUTE, SKIP_ITEM)
-- 3. Optional prescription (reseta) / item reference photo URL

ALTER TABLE pabili_orders
  ADD COLUMN IF NOT EXISTS category text NOT NULL DEFAULT 'OTHER'
    CHECK (category IN ('PHARMACY', 'PALENGKE', 'GROCERY', 'FOOD', 'OTHER')),
  ADD COLUMN IF NOT EXISTS substitution_policy text NOT NULL DEFAULT 'CALL_ME'
    CHECK (substitution_policy IN ('CALL_ME', 'ALLOW_SUBSTITUTE', 'SKIP_ITEM')),
  ADD COLUMN IF NOT EXISTS attachment_image_url text
    CHECK (length(attachment_image_url) <= 500);
