-- Mỗi dòng là một lần thanh toán VNPay, kèm thông tin hoàn tiền (TT01-TT04).
CREATE TABLE payments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    txn_ref VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL, -- mã gửi sang VNPay, mỗi lần thử một mã mới
    amount BIGINT NOT NULL, -- đơn vị đồng
    status VARCHAR(20) NOT NULL, -- REVIEW: nghi vấn, chờ quản trị viên
    vnp_transaction_no VARCHAR(20) NULL,
    response_code VARCHAR(2) NULL,
    transaction_status VARCHAR(2) NULL,
    expires_at DATETIME(6) NOT NULL,
    processed_at DATETIME(6) NULL,
    refund_reason VARCHAR(30) NULL,
    refund_note VARCHAR(500) NULL,
    refunded_by BIGINT NULL, -- users.id bên account-service
    refunded_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,

    CONSTRAINT uk_payments_txn UNIQUE (txn_ref),
    KEY ix_payments_reconcile (status, expires_at), -- tìm giao dịch cần đối soát
    CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT ck_payments_status CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED', 'REVIEW', 'REFUND_PENDING', 'REFUNDED')),
    CONSTRAINT ck_payments_reason CHECK (refund_reason IN ('SEAT_LOST', 'EVENT_CANCELLED', 'DUPLICATE_PAYMENT')),
    CONSTRAINT ck_payments_amount CHECK (amount > 0),
    CONSTRAINT ck_payments_refunded CHECK (status <> 'REFUNDED' OR (refunded_by IS NOT NULL AND refunded_at IS NOT NULL)) -- đã hoàn tiền phải có người và giờ xác nhận
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
