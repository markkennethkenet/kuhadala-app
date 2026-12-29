-- Update orders_delivery_split to account for Hapit (+₱15 Quick Stop) and Suki Free Delivery.
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_delivery_split;
ALTER TABLE orders ADD CONSTRAINT orders_delivery_split
  CHECK (suki_free_delivery OR (platform_fee_centavos + rider_earning_centavos = delivery_fee_centavos + quick_stop_fee_centavos));
