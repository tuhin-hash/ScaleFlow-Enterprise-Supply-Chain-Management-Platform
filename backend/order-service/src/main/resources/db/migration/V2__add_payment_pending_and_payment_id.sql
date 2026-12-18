ALTER TABLE orders ADD COLUMN status_v2 VARCHAR(32);
UPDATE orders SET status_v2 = status;
ALTER TABLE orders DROP COLUMN status;
ALTER TABLE orders RENAME COLUMN status_v2 TO status;
ALTER TABLE orders ALTER COLUMN status SET NOT NULL;
ALTER TABLE orders ADD CONSTRAINT orders_status_check CHECK (
    status IN ('PENDING', 'PAYMENT_PENDING', 'CONFIRMED', 'CANCELLED', 'FAILED')
);

ALTER TABLE orders ADD COLUMN payment_id UUID;
