package vn.ticketnow.account.profile;

import vn.ticketnow.account.user.PhoneNumbers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Chỉ có hai trường được sửa. Email, vai trò, trạng thái do client gửi lên bị bỏ qua. */
public record UpdateProfileRequest(
        @NotBlank(message = "Vui lòng nhập họ tên.")
        @Size(max = 100, message = "Họ tên không được dài quá 100 ký tự.")
        String fullName,

        @Pattern(regexp = "\\+?[0-9]{8,15}", message = "Số điện thoại không đúng định dạng.")
        String phone) {

    public UpdateProfileRequest {
        fullName = fullName == null ? null : fullName.strip();
        phone = PhoneNumbers.clean(phone);
    }
}
