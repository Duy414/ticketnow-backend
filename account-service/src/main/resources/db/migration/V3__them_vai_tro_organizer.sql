-- Thêm vai trò ORGANIZER (ban tổ chức sự kiện).
ALTER TABLE users
    DROP CHECK ck_users_role,
    ADD CONSTRAINT ck_users_role CHECK (role IN ('CUSTOMER', 'ORGANIZER', 'STAFF', 'ADMIN'));
