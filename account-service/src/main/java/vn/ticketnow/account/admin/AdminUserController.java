package vn.ticketnow.account.admin;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import vn.ticketnow.account.common.PageResponse;
import vn.ticketnow.account.user.Role;

/** Quyền ADMIN được kiểm tra chung cho /api/account/admin/** ở SecurityConfig và ActiveAdminInterceptor. */
@RestController
@RequestMapping("/api/account/admin/users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    @Operation(summary = "Danh sách người dùng", description = "Tìm theo email hoặc họ tên, lọc theo vai trò.")
    public PageResponse<AdminUserResponse> list(
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "Số trang phải từ 0 đến 1000000.")
            @Max(value = 1_000_000, message = "Số trang phải từ 0 đến 1000000.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Mỗi trang phải có từ 1 đến 100 dòng.")
            @Max(value = 100, message = "Mỗi trang phải có từ 1 đến 100 dòng.") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Role role) {
        return adminUserService.list(page, size, search, role);
    }

    @PatchMapping("/{id}/role")
    @Operation(summary = "Đổi vai trò", description = "Người bị đổi phải đăng nhập lại.")
    public AdminUserResponse changeRole(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id, @Valid @RequestBody ChangeRoleRequest request) {
        return adminUserService.changeRole(callerId(jwt), id, request.role());
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Khóa hoặc mở khóa", description = "ACTIVE cũng xóa khóa tạm do nhập sai mật khẩu.")
    public AdminUserResponse changeStatus(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id, @Valid @RequestBody ChangeStatusRequest request) {
        return adminUserService.changeStatus(callerId(jwt), id, request.status());
    }

    private static long callerId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
