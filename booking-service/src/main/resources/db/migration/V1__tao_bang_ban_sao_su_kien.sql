-- Bản sao sự kiện do event-service gửi sang khi mở bán.
CREATE TABLE sale_events (
    id BIGINT PRIMARY KEY, -- trùng events.id bên event-service
    title VARCHAR(200) NOT NULL,
    venue_name VARCHAR(150) NOT NULL,
    venue_address VARCHAR(255) NOT NULL,
    start_at DATETIME(6) NOT NULL,
    end_at DATETIME(6) NOT NULL,
    sale_start_at DATETIME(6) NOT NULL,
    sale_end_at DATETIME(6) NOT NULL,
    status VARCHAR(20) NOT NULL,
    sync_version INT NOT NULL, -- bỏ qua dữ liệu có phiên bản cũ hơn
    synced_at DATETIME(6) NOT NULL,

    CONSTRAINT ck_sale_events_status CHECK (status IN ('ON_SALE', 'SALE_STOPPED', 'CANCELLED'))
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Bản sao khu và giá.
CREATE TABLE sale_sections (
    id BIGINT PRIMARY KEY, -- trùng event_sections.id
    event_id BIGINT NOT NULL,
    name VARCHAR(50) NOT NULL,
    ticket_type_name VARCHAR(50) NOT NULL,
    price BIGINT NOT NULL, -- đơn vị đồng
    display_order INT NOT NULL,

    CONSTRAINT uk_sale_sections UNIQUE (event_id, name),
    CONSTRAINT fk_sale_sections_event FOREIGN KEY (event_id) REFERENCES sale_events (id),
    CONSTRAINT ck_sale_sections_price CHECK (price > 0)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Bản sao ghế, giữ nguyên id. Không lưu trạng thái đang giữ vì trạng thái đó nằm trong Redis.
CREATE TABLE event_seats (
    id BIGINT PRIMARY KEY, -- trùng seats.id
    event_id BIGINT NOT NULL,
    section_id BIGINT NOT NULL,
    row_index INT NOT NULL,
    row_label VARCHAR(5) NOT NULL,
    seat_number INT NOT NULL,
    is_blocked BOOLEAN NOT NULL DEFAULT FALSE, -- ghế không bán, đồng bộ không được ghi đè
    block_reason VARCHAR(200) NULL,

    CONSTRAINT uk_event_seats UNIQUE (section_id, row_label, seat_number),
    KEY ix_event_seats_event (event_id),
    CONSTRAINT fk_event_seats_event FOREIGN KEY (event_id) REFERENCES sale_events (id),
    CONSTRAINT fk_event_seats_section FOREIGN KEY (section_id) REFERENCES sale_sections (id)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
