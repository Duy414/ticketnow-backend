-- Tài khoản. Mỗi người có đúng một vai trò (TK01, TK02, TK04, TK05).
CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(100) NOT NULL, -- băm bằng BCrypt, không lưu mật khẩu gốc
    full_name VARCHAR(100) NOT NULL,
    phone VARCHAR(20) NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', -- LOCKED: quản trị viên khóa
    failed_login_count INT NOT NULL DEFAULT 0, -- số lần nhập sai liên tiếp
    locked_until DATETIME(6) NULL, -- khóa tạm vì nhập sai nhiều lần
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,

    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('CUSTOMER', 'STAFF', 'ADMIN')),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'LOCKED'))
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
