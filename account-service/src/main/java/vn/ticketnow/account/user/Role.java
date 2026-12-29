package vn.ticketnow.account.user;

/** Phải khớp với ràng buộc ck_users_role trong database. */
public enum Role {
    CUSTOMER,
    ORGANIZER,
    STAFF,
    ADMIN
}
