-- New enum values for the business features (admin role, cancellations, failed deliveries).
-- Kept in their own migration: PostgreSQL does not allow a new enum value to be used in the
-- same transaction that adds it, and every migration file runs in one transaction.

ALTER TYPE user_role ADD VALUE IF NOT EXISTS 'ADMIN';

ALTER TYPE order_status ADD VALUE IF NOT EXISTS 'CANCELLED';
ALTER TYPE order_status ADD VALUE IF NOT EXISTS 'FAILED_DELIVERY';
