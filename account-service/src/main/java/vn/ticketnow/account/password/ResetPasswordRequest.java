package vn.ticketnow.account.password;

import jakarta.validation.constraints.NotBlank;
import vn.ticketnow.account.user.NewPassword;

/** token lấy từ phần sau #token= trong link. */
public record ResetPasswordRequest(
        @NotBlank(message = "Thiếu mã đặt lại mật khẩu.") String token,
        @NewPassword String password) {

    /** Che token và mật khẩu, vì Spring in đối tượng này ra log khi bật DEBUG. */
    @Override
    public String toString() {
        return "ResetPasswordRequest[***]";
    }
}
