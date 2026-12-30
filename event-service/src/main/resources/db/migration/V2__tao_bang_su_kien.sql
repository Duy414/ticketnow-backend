-- Sự kiện (SK01-SK03, QS01-QS03). Thời gian lưu theo UTC.
CREATE TABLE events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_id BIGINT NOT NULL,
    venue_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT NULL,
    image_url VARCHAR(500) NULL,
    start_at DATETIME(6) NOT NULL,
    end_at DATETIME(6) NOT NULL,
    sale_start_at DATETIME(6) NOT NULL,
    sale_end_at DATETIME(6) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    sale_opened_at DATETIME(6) NULL, -- có giá trị thì không sửa sơ đồ ghế nữa
    cancelled_at DATETIME(6) NULL,
    cancel_reason VARCHAR(500) NULL,
    sync_version INT NOT NULL DEFAULT 0, -- tăng khi có thay đổi cần gửi booking-service
    synced_version INT NOT NULL DEFAULT 0, -- phiên bản booking-service đã nhận
    created_by BIGINT NOT NULL, -- users.id bên account-service
    version BIGINT NOT NULL DEFAULT 0, -- khóa lạc quan của JPA
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,

    KEY ix_events_status_start (status, start_at),
    CONSTRAINT fk_events_category FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT fk_events_venue FOREIGN KEY (venue_id) REFERENCES venues (id),
    CONSTRAINT ck_events_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ON_SALE', 'SALE_STOPPED', 'CANCELLED')),
    CONSTRAINT ck_events_time CHECK (start_at < end_at AND sale_start_at < sale_end_at AND sale_end_at <= end_at)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
