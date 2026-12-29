package vn.ticketnow.account.auth;

import java.util.Locale;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

public record LoginRequest(
        @NotBlank(message = "Vui lòng nhập email.") String email,
        @NotEmpty(message = "Vui lòng nhập mật khẩu.") String password) {

    public LoginRequest {
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    /** Che mật khẩu, vì Spring in đối tượng này ra log khi bật DEBUG. */
    @Override
    public String toString() {
        return "LoginRequest[email=" + email + ", password=***]";
    }
}
