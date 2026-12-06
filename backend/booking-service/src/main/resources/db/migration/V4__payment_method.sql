ALTER TABLE payments ADD COLUMN payment_method VARCHAR(16) NOT NULL DEFAULT 'UNKNOWN';

-- Nhận diện giao dịch cũ theo dấu hiệu do từng luồng tạo.
UPDATE payments
SET payment_method = CASE
    WHEN id LIKE 'SEED-PAY-%' AND request_id LIKE 'SEED-REQ-%' THEN 'SEED'
    WHEN provider_txn_id = CONCAT('SIM-', request_id) THEN 'SIMULATED'
    WHEN request_id REGEXP '^[0-9]+$' THEN 'PAYOS'
    WHEN request_id = CONCAT('REQ-', booking_id) THEN 'MOMO'
    ELSE 'UNKNOWN'
END;

ALTER TABLE payments ALTER COLUMN payment_method DROP DEFAULT;
