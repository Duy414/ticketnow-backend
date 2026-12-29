package vn.ticketnow.account.profile;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import vn.ticketnow.account.auth.AuthController;
import vn.ticketnow.account.user.UserResponse;

@RestController
@RequestMapping("/api/account/me")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    @Operation(summary = "Xem hồ sơ của tôi")
    public UserResponse get(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return profileService.get(userId(jwt));
    }

    @PutMapping
    @Operation(summary = "Sửa họ tên và số điện thoại", description = "Bỏ trống phone là xóa số điện thoại.")
    public UserResponse update(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateProfileRequest request) {
        return profileService.update(userId(jwt), request);
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Đổi mật khẩu", description = "Giữ phiên hiện tại, các thiết bị khác phải đăng nhập lại.")
    public void changePassword(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request,
            @Parameter(hidden = true)
            @CookieValue(name = AuthController.REFRESH_COOKIE, required = false) String refreshToken) {
        profileService.changePassword(userId(jwt), request, refreshToken);
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
