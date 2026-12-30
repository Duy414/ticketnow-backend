-- Email khác dấu là hai email khác nhau (jose và josé), vẫn không phân biệt chữ hoa chữ thường.
-- Ràng buộc uk_users_email được giữ nguyên.
ALTER TABLE users
    MODIFY email VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci NOT NULL;
