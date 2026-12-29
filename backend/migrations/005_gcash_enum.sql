-- Add GCASH payment method enum value (must run in its own transaction before being referenced).
ALTER TYPE payment_method ADD VALUE IF NOT EXISTS 'GCASH';
