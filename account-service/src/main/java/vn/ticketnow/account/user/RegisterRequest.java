package vn.ticketnow.account.user;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Không có trường vai trò: client gửi lên cũng bị bỏ qua. */
public record RegisterRequest(
        @NotBlank(message = "Vui lòng nhập email.")
        @Email(regexp = FULL_DOMAIN, message = "Email không đúng định dạng.")
        @Size(max = 255, message = "Email không được dài quá 255 ký tự.")
        String email,

        @NewPassword
        String password,

        @NotBlank(message = "Vui lòng nhập họ tên.")
        @Size(max = 100, message = "Họ tên không được dài quá 100 ký tự.")
        String fullName,

        @Pattern(regexp = "\\+?[0-9]{8,15}", message = "Số điện thoại không đúng định dạng.")
        String phone) {

    /**
     * Tên miền phải có dấu chấm và phần đuôi từ 2 ký tự; @Email mặc định nhận cả "an@a".
     * Cho qua chuỗi rỗng, vì @NotBlank đã báo lỗi đó.
     */
    private static final String FULL_DOMAIN = "(.+@[^@]+\\.[^.@]{2,})?";

    public RegisterRequest {
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        fullName = fullName == null ? null : fullName.strip();
        phone = PhoneNumbers.clean(phone);
    }

    /** Che mật khẩu, vì Spring in đối tượng này ra log khi bật DEBUG. */
    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", password=***]";
    }
}
