-- Seed the four active Monkayo pilot barangays so production starts ready
-- for partner applications, store orders, and KuhaRun requests.
INSERT INTO service_areas (barangay, municipality, province, delivery_fee_centavos, distance_km, is_active)
VALUES
  ('Poblacion', 'Monkayo', 'Davao de Oro', 3500, 2.00, true),
  ('Baylo',     'Monkayo', 'Davao de Oro', 4500, 4.00, true),
  ('San Jose',  'Monkayo', 'Davao de Oro', 5500, 5.00, true),
  ('Banlag',    'Monkayo', 'Davao de Oro', 6500, 6.00, true)
ON CONFLICT (barangay, municipality, province) DO NOTHING;
