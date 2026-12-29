-- Update orders_total_matches check constraint to include quick_stop_fee_centavos (Hapit +₱15).
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_total_matches;
ALTER TABLE orders ADD CONSTRAINT orders_total_matches
  CHECK (total_centavos = subtotal_centavos + delivery_fee_centavos + quick_stop_fee_centavos);
