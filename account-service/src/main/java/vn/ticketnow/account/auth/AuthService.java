package vn.ticketnow.account.auth;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.ticketnow.account.common.SecureTokens;
import vn.ticketnow.account.common.UnauthorizedException;
import vn.ticketnow.account.user.User;
import vn.ticketnow.account.user.UserRepository;

@Service
public class AuthService {

    /** Dùng chung cho mọi lỗi đăng nhập, để người lạ không dò được email nào có tài khoản. */
    private static final String LOGIN_ERROR = "Email hoặc mật khẩu không đúng, hoặc tài khoản đang bị khóa.";
    private static final String REFRESH_ERROR = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn.";
    private static final int BCRYPT_MAX_BYTES = 72;

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final TokenService tokenService;
    private final PasswordEncoder passwordEncoder;
    private final String dummyHash;

    public AuthService(UserRepository users, RefreshTokenRepository refreshTokens, TokenService tokenService,
            PasswordEncoder passwordEncoder) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.tokenService = tokenService;
        this.passwordEncoder = passwordEncoder;
        this.dummyHash = passwordEncoder.encode("khong-dung-de-dang-nhap");
    }

    /** noRollbackFor: số lần nhập sai vẫn phải được lưu khi request trả 401. */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public IssuedTokens login(LoginRequest request) {
        Optional<User> found = users.findIdByEmail(request.email()).flatMap(users::findByIdForUpdate);
        // Email không tồn tại vẫn chạy BCrypt, để thời gian phản hồi không làm lộ điều đó.
        boolean passwordMatches = matches(request.password(), found.map(User::getPasswordHash).orElse(dummyHash));

        User user = found.orElseThrow(() -> new UnauthorizedException(LOGIN_ERROR));
        Instant now = Instant.now();
        if (user.isLockedByAdmin() || user.isTemporarilyLocked(now)) {
            throw new UnauthorizedException(LOGIN_ERROR);
        }
        if (!passwordMatches) {
            user.recordFailedLogin(now);
            throw new UnauthorizedException(LOGIN_ERROR);
        }
        user.resetFailedLogins();
        return tokenService.issue(user, now);
    }

    /** noRollbackFor: token của tài khoản bị khóa cũng bị hủy luôn. */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public IssuedTokens refresh(String refreshToken) {
        if (refreshToken == null) {
            throw new UnauthorizedException(REFRESH_ERROR);
        }
        String hash = SecureTokens.hash(refreshToken);
        // Khóa người dùng trước, để không cấp token mới đúng lúc admin đang hủy phiên của người đó.
        User user = refreshTokens.findUserId(hash).flatMap(users::findByIdForUpdate)
                .orElseThrow(() -> new UnauthorizedException(REFRESH_ERROR));
        Instant now = Instant.now();
        if (refreshTokens.revokeActive(hash, now) == 0) {
            throw new UnauthorizedException(REFRESH_ERROR);
        }
        if (user.isLockedByAdmin()) {
            throw new UnauthorizedException(REFRESH_ERROR);
        }
        return tokenService.issue(user, now);
    }

    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken != null) {
            refreshTokens.revokeActive(SecureTokens.hash(refreshToken), Instant.now());
        }
    }

    /** Đổi mật khẩu xong thì hủy các phiên khác. currentToken null thì hủy hết. Gọi khi đã khóa dòng user. */
    @Transactional
    public void revokeOtherSessions(Long userId, String currentToken) {
        String keep = currentToken == null ? "" : SecureTokens.hash(currentToken);
        refreshTokens.revokeOthersOfUser(userId, keep, Instant.now());
    }

    /** BCrypt chỉ so 72 byte đầu, nên mật khẩu dài hơn phải coi là sai. */
    private boolean matches(String password, String hash) {
        return passwordEncoder.matches(password, hash)
                && password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
    }
}
