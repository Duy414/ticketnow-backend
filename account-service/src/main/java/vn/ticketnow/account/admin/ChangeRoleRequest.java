package vn.ticketnow.account.admin;

import jakarta.validation.constraints.NotNull;
import vn.ticketnow.account.user.Role;

public record ChangeRoleRequest(@NotNull(message = "Vui lòng chọn vai trò.") Role role) {
}
