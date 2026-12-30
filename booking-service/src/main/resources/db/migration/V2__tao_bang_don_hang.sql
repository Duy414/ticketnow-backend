-- Đơn hàng (DV03-DV07, VE03, VE05). Thời gian lưu theo UTC.
CREATE TABLE orders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_code VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL, -- mã ngẫu nhiên, cũng là giá trị khóa trong Redis
    user_id BIGINT NOT NULL, -- users.id bên account-service
    customer_name VARCHAR(100) NOT NULL,
    customer_email VARCHAR(255) NOT NULL,
    event_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL,
    total_amount BIGINT NOT NULL, -- đơn vị đồng, server tính
    hold_expires_at DATETIME(6) NOT NULL, -- lúc tạo cộng 10 phút
    paid_at DATETIME(6) NULL,
    version BIGINT NOT NULL DEFAULT 0, -- khóa lạc quan của JPA
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,

    CONSTRAINT uk_orders_code UNIQUE (order_code),
    UNIQUE KEY uk_orders_one_open_hold (event_id, (CASE WHEN status = 'PENDING_PAYMENT' THEN user_id END)), -- mỗi người một đơn đang chờ thanh toán cho mỗi sự kiện
    KEY ix_orders_user (user_id, created_at),
    KEY ix_orders_expire (status, hold_expires_at), -- tìm đơn quá hạn giữ
    KEY ix_orders_paid (status, paid_at), -- thống kê doanh thu
    KEY ix_orders_event (event_id, status),
    KEY ix_orders_email (customer_email),
    CONSTRAINT fk_orders_event FOREIGN KEY (event_id) REFERENCES sale_events (id),
    CONSTRAINT ck_orders_status CHECK (status IN ('PENDING_PAYMENT', 'PAID', 'EXPIRED', 'CANCELLED', 'REFUND_PENDING', 'REFUNDED')),
    CONSTRAINT ck_orders_total CHECK (total_amount > 0)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Các ghế trong đơn.
CREATE TABLE order_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    event_seat_id BIGINT NOT NULL,
    price BIGINT NOT NULL, -- giá lúc đặt

    CONSTRAINT uk_order_items UNIQUE (order_id, event_seat_id),
    CONSTRAINT fk_items_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_items_seat FOREIGN KEY (event_seat_id) REFERENCES event_seats (id)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
