-- Giữ nguyên mã PayOS cũ. Các payment mới dùng số do MySQL cấp để sinh mã riêng.
ALTER TABLE payments ADD COLUMN order_sequence BIGINT NOT NULL AUTO_INCREMENT UNIQUE;
CREATE INDEX idx_payment_request ON payments(request_id);
