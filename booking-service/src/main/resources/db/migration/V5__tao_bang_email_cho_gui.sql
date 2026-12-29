-- Email chờ gửi, ghi cùng transaction với vé (VE02).
CREATE TABLE email_outbox (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    type VARCHAR(30) NOT NULL,
    recipient VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6) NOT NULL,
    last_error VARCHAR(500) NULL,
    sent_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,

    KEY ix_outbox_pending (status, next_attempt_at), -- tìm email đến lượt gửi
    CONSTRAINT fk_outbox_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT ck_outbox_type CHECK (type IN ('TICKET_ISSUED', 'EVENT_CANCELLED')),
    CONSTRAINT ck_outbox_status CHECK (status IN ('PENDING', 'SENT', 'FAILED'))
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
