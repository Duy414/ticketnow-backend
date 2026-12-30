package vn.ticketnow.account.user;

/** Phải khớp với ràng buộc ck_users_status trong database. */
public enum UserStatus {
    ACTIVE,
    /** Quản trị viên khóa, khác với khóa tạm vì nhập sai mật khẩu. */
    LOCKED
}
