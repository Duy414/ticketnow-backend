-- Vé điện tử, mỗi ghế một vé (VE01, VE04, SV01).
CREATE TABLE tickets (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    event_id BIGINT NOT NULL,
    event_seat_id BIGINT NOT NULL,
    ticket_code VARCHAR(12) CHARACTER SET ascii COLLATE ascii_bin NOT NULL, -- mã nhập tay, QR chứa đúng mã này
    status VARCHAR(20) NOT NULL DEFAULT 'VALID',
    checked_in_at DATETIME(6) NULL,
    checked_in_by BIGINT NULL, -- users.id bên account-service
    issued_at DATETIME(6) NOT NULL,

    CONSTRAINT uk_tickets_seat UNIQUE (event_seat_id), -- chốt chặn cuối chống bán trùng ghế, không được bỏ
    CONSTRAINT uk_tickets_code UNIQUE (ticket_code),
    KEY ix_tickets_event (event_id, status),
    CONSTRAINT fk_tickets_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_tickets_event FOREIGN KEY (event_id) REFERENCES sale_events (id),
    CONSTRAINT fk_tickets_seat FOREIGN KEY (event_seat_id) REFERENCES event_seats (id),
    CONSTRAINT ck_tickets_status CHECK (status IN ('VALID', 'USED', 'CANCELLED')),
    CONSTRAINT ck_tickets_used CHECK (status <> 'USED' OR (checked_in_at IS NOT NULL AND checked_in_by IS NOT NULL)) -- vé đã dùng phải có giờ và người soát
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Mọi lần nhập mã vé, kể cả mã sai (SV03).
CREATE TABLE check_in_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT NOT NULL,
    ticket_id BIGINT NULL, -- trống khi mã không tồn tại
    entered_code VARCHAR(50) NOT NULL,
    result VARCHAR(20) NOT NULL,
    staff_id BIGINT NOT NULL, -- users.id bên account-service
    staff_name VARCHAR(100) NOT NULL,
    created_at DATETIME(6) NOT NULL,

    KEY ix_checkin_event (event_id, created_at),
    CONSTRAINT fk_checkin_event FOREIGN KEY (event_id) REFERENCES sale_events (id),
    CONSTRAINT fk_checkin_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT ck_checkin_result CHECK (result IN ('ACCEPTED', 'ALREADY_USED', 'WRONG_EVENT', 'NOT_FOUND', 'CANCELLED'))
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
