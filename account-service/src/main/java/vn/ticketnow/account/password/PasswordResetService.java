package vn.ticketnow.account.password;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import vn.ticketnow.account.auth.RefreshTokenRepository;
import vn.ticketnow.account.common.BadRequestException;
import vn.ticketnow.account.common.SecureTokens;
import vn.ticketnow.account.user.User;
import vn.ticketnow.account.user.UserRepository;

@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final Duration LINK_TTL = Duration.ofMinutes(30);
    private static final Duration MIN_INTERVAL = Duration.ofMinutes(1);

    private final UserRepository users;
    private final PasswordResetTokenRepository resetTokens;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final ResetLinkSender linkSender;
    private final TaskExecutor executor;
    private final TransactionTemplate transaction;
    private final String linkPrefix;

    PasswordResetService(UserRepository users, PasswordResetTokenRepository resetTokens,
            RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder, ResetLinkSender linkSender,
            @Qualifier("passwordResetExecutor") TaskExecutor executor, PlatformTransactionManager transactionManager,
            @Value("${app.frontend-url}") String frontendUrl) {
        this.users = users;
        this.resetTokens = resetTokens;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.linkSender = linkSender;
        this.executor = executor;
        this.transaction = new TransactionTemplate(transactionManager);
        // Sau khi chờ khóa dòng user, phải đọc được link mà request trước vừa tạo.
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        // Token nằm sau dấu # nên không bị gửi tới máy chủ web hay lộ qua Referer.
        this.linkPrefix = frontendUrl.strip().replaceAll("/+$", "") + "/dat-lai-mat-khau#token=";
    }

    /** Chỉ xếp hàng rồi trả về ngay, để thời gian phản hồi không làm lộ email có tồn tại hay không. */
    public void requestLink(String email) {
        try {
            executor.execute(() -> createAndSend(email));
        } catch (TaskRejectedException e) {
            log.warn("Hàng đợi quên mật khẩu đã đầy, bỏ qua một yêu cầu.");
        }
    }

    private void createAndSend(String email) {
        try {
            Optional<ResetLink> link = transaction.execute(status -> createLink(email));
            // Gửi mail sau khi transaction xong, để không giữ kết nối database trong lúc chờ SMTP.
            link.ifPresent(l -> linkSender.send(l.email(), linkPrefix + l.token()));
        } catch (RuntimeException e) {
            log.error("Không xử lý được yêu cầu quên mật khẩu: {}", e.getClass().getSimpleName());
        }
    }

    /** Trả rỗng nếu email không có tài khoản hoặc vừa được gửi link trong vòng một phút. */
    private Optional<ResetLink> createLink(String email) {
        Optional<User> user = users.findIdByEmail(email).flatMap(users::findByIdForUpdate);
        Instant now = Instant.now();
        if (user.isEmpty()
                || resetTokens.existsByUserIdAndCreatedAtAfter(user.get().getId(), now.minus(MIN_INTERVAL))) {
            return Optional.empty();
        }
        Long userId = user.get().getId();
        resetTokens.cancelAllOfUser(userId, now);
        String token = SecureTokens.generate();
        resetTokens.save(new PasswordResetToken(userId, SecureTokens.hash(token), now.plus(LINK_TTL)));
        return Optional.of(new ResetLink(user.get().getEmail(), token));
    }

    /** email lấy từ database, không dùng email người gọi nhập, để link không tới nhầm hộp thư. */
    private record ResetLink(String email, String token) {

        @Override
        public String toString() {
            return "ResetLink[***]";
        }
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String hash = SecureTokens.hash(request.token());
        // Luôn khóa users trước rồi mới đến các bảng token, giống những chỗ khác.
        User user = resetTokens.findUserId(hash).flatMap(users::findByIdForUpdate)
                .orElseThrow(PasswordResetService::invalidLink);
        Instant now = Instant.now();
        if (resetTokens.consume(hash, now) == 0) {
            throw invalidLink();
        }
        user.changePassword(passwordEncoder.encode(request.password()));
        resetTokens.cancelAllOfUser(user.getId(), now);
        refreshTokens.revokeAllOfUser(user.getId(), now);
    }

    private static BadRequestException invalidLink() {
        return new BadRequestException("token", "Link đặt lại mật khẩu không hợp lệ, đã dùng hoặc đã hết hạn.");
    }
}
