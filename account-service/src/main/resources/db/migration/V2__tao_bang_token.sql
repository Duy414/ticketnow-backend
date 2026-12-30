-- Token dài hạn để duy trì đăng nhập và đăng xuất (TK02).
CREATE TABLE refresh_tokens (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL, -- SHA-256 của token
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6) NULL, -- có giá trị là đã đăng xuất
    created_at DATETIME(6) NOT NULL,

    CONSTRAINT uk_refresh_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES users (id)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Liên kết đặt lại mật khẩu, dùng một lần và có hạn (TK03).
CREATE TABLE password_reset_tokens (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL, -- SHA-256 của token
    expires_at DATETIME(6) NOT NULL,
    used_at DATETIME(6) NULL, -- mỗi liên kết dùng một lần
    created_at DATETIME(6) NOT NULL,

    CONSTRAINT uk_reset_hash UNIQUE (token_hash),
    CONSTRAINT fk_reset_user FOREIGN KEY (user_id) REFERENCES users (id)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
