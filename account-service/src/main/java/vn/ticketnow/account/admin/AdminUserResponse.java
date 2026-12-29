package vn.ticketnow.account.admin;

import java.time.Instant;

import vn.ticketnow.account.user.Role;
import vn.ticketnow.account.user.User;
import vn.ticketnow.account.user.UserStatus;

/** lockedUntil chỉ có giá trị khi đang bị khóa tạm vì nhập sai mật khẩu nhiều lần. */
public record AdminUserResponse(Long id, String email, String fullName, String phone, Role role,
        UserStatus status, Instant lockedUntil, Instant createdAt) {

    static AdminUserResponse from(User user) {
        return new AdminUserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(),
                user.getRole(), user.getStatus(),
                user.isTemporarilyLocked(Instant.now()) ? user.getLockedUntil() : null,
                user.getCreatedAt());
    }
}
