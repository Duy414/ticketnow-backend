package vn.ticketnow.account.admin;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import vn.ticketnow.account.user.RegisterRequest;
import vn.ticketnow.account.user.Role;
import vn.ticketnow.account.user.User;
import vn.ticketnow.account.user.UserRepository;

/** Tạo ADMIN đầu tiên khi khởi động. Có vấn đề thì chỉ cảnh báo, không chặn service và không in mật khẩu. */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final Environment environment;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;

    public AdminBootstrap(Environment environment, UserRepository users, PasswordEncoder passwordEncoder,
            Validator validator) {
        this.environment = environment;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsByRole(Role.ADMIN)) {
            return;
        }
        String email;
        String password;
        try {
            email = environment.getProperty("app.admin.email", "");
            password = environment.getProperty("app.admin.password", "");
        } catch (IllegalArgumentException e) {
            // Không ghi lỗi gốc, vì nội dung lỗi chứa nguyên giá trị.
            log.warn("Chưa tạo ADMIN: ADMIN_EMAIL hoặc ADMIN_PASSWORD không được chứa chuỗi ${...}.");
            return;
        }
        if (email.isBlank() || password.isEmpty()) {
            log.warn("Chưa có ADMIN nào. Hãy đặt ADMIN_EMAIL và ADMIN_PASSWORD rồi khởi động lại.");
            return;
        }

        // Dùng chung quy tắc email và mật khẩu với đăng ký.
        RegisterRequest admin = new RegisterRequest(email, password, "Quản trị viên", null);
        var violations = validator.validate(admin);
        if (!violations.isEmpty()) {
            log.warn("Chưa tạo ADMIN: {}", violations.stream()
                    .map(ConstraintViolation::getMessage).sorted().collect(Collectors.joining(" ")));
            return;
        }
        if (users.findIdByEmail(admin.email()).isPresent()) {
            log.warn("Chưa tạo ADMIN: ADMIN_EMAIL đã thuộc một tài khoản khác. Không tự nâng quyền tài khoản đó.");
            return;
        }
        try {
            users.saveAndFlush(new User(admin.email(), passwordEncoder.encode(admin.password()),
                    admin.fullName(), null, Role.ADMIN));
            log.info("Đã tạo ADMIN đầu tiên từ ADMIN_EMAIL.");
        } catch (DataIntegrityViolationException e) {
            log.warn("Chưa tạo ADMIN: không lưu được, có thể email vừa được đăng ký.");
        }
    }
}
