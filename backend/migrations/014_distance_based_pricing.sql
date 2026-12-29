-- Distance-based delivery & Pabili pricing:
-- Base fee: ₱35 for the first 3 km (Rider ₱30 / Kuhadala ₱5)
-- Extra distance: +₱10 per km beyond 3 km (goes to Rider)
-- Max delivery radius: 10 km

ALTER TABLE platform_settings
  ADD COLUMN IF NOT EXISTS base_delivery_fee_centavos integer NOT NULL DEFAULT 3500 CHECK (base_delivery_fee_centavos BETWEEN 0 AND 100000),
  ADD COLUMN IF NOT EXISTS base_delivery_distance_km  numeric(5,2) NOT NULL DEFAULT 3.00 CHECK (base_delivery_distance_km BETWEEN 0 AND 50),
  ADD COLUMN IF NOT EXISTS extra_km_fee_centavos      integer NOT NULL DEFAULT 1000 CHECK (extra_km_fee_centavos BETWEEN 0 AND 50000),
  ADD COLUMN IF NOT EXISTS max_delivery_distance_km   numeric(5,2) NOT NULL DEFAULT 10.00 CHECK (max_delivery_distance_km BETWEEN 1 AND 100);

ALTER TABLE service_areas
  ADD COLUMN IF NOT EXISTS distance_km numeric(5,2) NOT NULL DEFAULT 2.00 CHECK (distance_km BETWEEN 0 AND 100);

-- Update default Poblacion fee from legacy ₱30 to ₱35 base rate if untouched.
UPDATE service_areas
   SET delivery_fee_centavos = 3500,
       distance_km = 2.00
 WHERE barangay = 'Poblacion'
   AND delivery_fee_centavos = 3000;
