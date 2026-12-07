ALTER TABLE payments ADD COLUMN payos_checkout_attempted BOOLEAN NOT NULL DEFAULT FALSE;

-- Link đã lưu xác nhận từng mở một phiên PayOS. Đối soát lại các link cũ đã đóng ở Booking.
UPDATE payments
SET payos_checkout_attempted = TRUE,
    status = CASE WHEN status IN ('CANCELLED', 'EXPIRED') THEN 'PENDING' ELSE status END
WHERE payment_method = 'PAYOS' AND pay_url IS NOT NULL AND pay_url <> '';
