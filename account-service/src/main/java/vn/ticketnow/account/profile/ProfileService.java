package vn.ticketnow.account.profile;

import java.time.Instant;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.ticketnow.account.auth.AuthService;
import vn.ticketnow.account.common.BadRequestException;
import vn.ticketnow.account.common.UnauthorizedException;
import vn.ticketnow.account.password.PasswordResetTokenRepository;
import vn.ticketnow.account.user.User;
import vn.ticketnow.account.user.UserRepository;
import vn.ticketnow.account.user.UserResponse;

@Service
public class ProfileService {

    private final UserRepository users;
    private final PasswordResetTokenRepository resetTokens;
    private final AuthService authService;
    private final PasswordEncoder passwordEncoder;

    public ProfileService(UserRepository users, PasswordResetTokenRepository resetTokens, AuthService authService,
            PasswordEncoder passwordEncoder) {
        this.users = users;
        this.resetTokens = resetTokens;
        this.authService = authService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UserResponse get(long userId) {
        return UserResponse.from(requireActive(users.findById(userId)));
    }

    /** Khóa dòng user, vì Hibernate ghi lại mọi cột và có thể đè lên thay đổi cùng lúc của admin. */
    @Transactional
    public UserResponse update(long userId, UpdateProfileRequest request) {
        User user = requireActive(users.findByIdForUpdate(userId));
        user.updateProfile(request.fullName(), request.phone());
        return UserResponse.from(user);
    }

    /**
     * Mật khẩu cũ sai được tính như đăng nhập sai, để người cầm trộm access token không dò được mật khẩu.
     * noRollbackFor: số lần sai vẫn phải được lưu khi trả 400.
     */
    @Transactional(noRollbackFor = BadRequestException.class)
    public void changePassword(long userId, ChangePasswordRequest request, String refreshToken) {
        User user = requireActive(users.findByIdForUpdate(userId));
        Instant now = Instant.now();
        if (user.isTemporarilyLocked(now)) {
            throw wrongPassword();
        }
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            user.recordFailedLogin(now);
            throw wrongPassword();
        }
        user.changePassword(passwordEncoder.encode(request.newPassword()));
        resetTokens.cancelAllOfUser(userId, now);
        authService.revokeOtherSessions(userId, refreshToken);
    }

    /** Access token còn hạn nhưng tài khoản đã bị admin khóa thì coi như chưa đăng nhập. */
    private static User requireActive(Optional<User> user) {
        return user.filter(u -> !u.isLockedByAdmin())
                .orElseThrow(() -> new UnauthorizedException("Tài khoản không còn hoạt động."));
    }

    private static BadRequestException wrongPassword() {
        return new BadRequestException("currentPassword",
                "Mật khẩu hiện tại không đúng, hoặc bạn đã nhập sai quá nhiều lần.");
    }
}
