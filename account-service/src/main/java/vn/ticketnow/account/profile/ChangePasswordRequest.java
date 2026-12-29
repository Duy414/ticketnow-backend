package vn.ticketnow.account.profile;

import jakarta.validation.constraints.NotEmpty;
import vn.ticketnow.account.user.MaxBytes;
import vn.ticketnow.account.user.NewPassword;

public record ChangePasswordRequest(
        // BCrypt chỉ so 72 byte đầu, nên mật khẩu dài hơn chắc chắn không đúng.
        @NotEmpty(message = "Vui lòng nhập mật khẩu hiện tại.")
        @MaxBytes(value = 72, message = "Mật khẩu hiện tại không đúng.")
        String currentPassword,

        @NewPassword String newPassword) {

    /** Che mật khẩu, vì Spring in đối tượng này ra log khi bật DEBUG. */
    @Override
    public String toString() {
        return "ChangePasswordRequest[***]";
    }
}
