package vn.ticketnow.account.auth;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;

/** {@code @SecurityRequirements} rỗng: trên Swagger các API này không cần access token. */
@RestController
@RequestMapping("/api/account")
@SecurityRequirements
public class AuthController {

    public static final String REFRESH_COOKIE = "refresh_token";

    private final AuthService authService;
    private final boolean secureCookie;

    public AuthController(AuthService authService, @Value("${app.refresh-cookie.secure}") boolean secureCookie) {
        this.authService = authService;
        this.secureCookie = secureCookie;
    }

    @PostMapping("/login")
    @Operation(summary = "Đăng nhập", description = "Trả access token; refresh token nằm trong cookie HttpOnly.")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return respond(authService.login(request));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Làm mới token", description = "Trình duyệt tự gửi cookie. Token cũ bị hủy.")
    public ResponseEntity<TokenResponse> refresh(
            @Parameter(hidden = true) @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        return respond(authService.refresh(refreshToken));
    }

    @PostMapping("/logout")
    @Operation(summary = "Đăng xuất", description = "Hủy refresh token và xóa cookie.")
    public ResponseEntity<Void> logout(
            @Parameter(hidden = true) @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        authService.logout(refreshToken);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    private ResponseEntity<TokenResponse> respond(IssuedTokens tokens) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(tokens.refreshToken(), TokenService.REFRESH_TOKEN_TTL))
                .body(new TokenResponse(tokens.accessToken(), "Bearer", TokenService.ACCESS_TOKEN_TTL.toSeconds()));
    }

    private String cookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path("/api/account")
                .maxAge(maxAge)
                .build()
                .toString();
    }
}
