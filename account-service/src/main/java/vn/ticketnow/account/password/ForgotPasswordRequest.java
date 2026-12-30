package vn.ticketnow.account.password;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record ForgotPasswordRequest(
        @NotBlank(message = "Vui lòng nhập email.")
        @Email(message = "Email không đúng định dạng.")
        String email) {

    public ForgotPasswordRequest {
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
