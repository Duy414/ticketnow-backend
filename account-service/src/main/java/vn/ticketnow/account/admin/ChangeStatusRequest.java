package vn.ticketnow.account.admin;

import jakarta.validation.constraints.NotNull;
import vn.ticketnow.account.user.UserStatus;

public record ChangeStatusRequest(@NotNull(message = "Vui lòng chọn trạng thái.") UserStatus status) {
}
