-- Khu ghế, hạng vé và giá (GH01, GH02).
CREATE TABLE event_sections (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT NOT NULL,
    name VARCHAR(50) NOT NULL,
    ticket_type_name VARCHAR(50) NOT NULL, -- tên hạng vé
    price BIGINT NOT NULL, -- đơn vị đồng
    row_count INT NOT NULL,
    seats_per_row INT NOT NULL,
    display_order INT NOT NULL, -- thứ tự từ sân khấu ra

    CONSTRAINT uk_sections_name UNIQUE (event_id, name),
    CONSTRAINT fk_sections_event FOREIGN KEY (event_id) REFERENCES events (id),
    CONSTRAINT ck_sections CHECK (price > 0 AND row_count > 0 AND seats_per_row > 0)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Ghế gốc, sinh tự động từ số hàng và số ghế mỗi hàng (GH01).
CREATE TABLE seats (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    section_id BIGINT NOT NULL,
    row_index INT NOT NULL, -- thứ tự hàng để vẽ
    row_label VARCHAR(5) NOT NULL,
    seat_number INT NOT NULL,

    CONSTRAINT uk_seats_position UNIQUE (section_id, row_label, seat_number), -- không có hai ghế cùng vị trí
    CONSTRAINT fk_seats_section FOREIGN KEY (section_id) REFERENCES event_sections (id)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
