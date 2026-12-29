package vn.ticketnow.account.user;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class RegisterService {

    private static final String EMAIL_CONSTRAINT = "uk_users_email";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public RegisterService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    /** Không kiểm tra email trước khi lưu: ràng buộc UNIQUE chặn được cả hai yêu cầu gửi cùng lúc. */
    public User register(RegisterRequest request) {
        User user = new User(request.email(), passwordEncoder.encode(request.password()),
                request.fullName(), request.phone(), Role.CUSTOMER);
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            if (isDuplicateEmail(e)) {
                throw new EmailAlreadyUsedException();
            }
            throw e;
        }
    }

    private static boolean isDuplicateEmail(DataIntegrityViolationException e) {
        if (!(e.getCause() instanceof ConstraintViolationException cause) || cause.getConstraintName() == null) {
            return false;
        }
        // MySQL trả tên kèm tên bảng: users.uk_users_email.
        String name = cause.getConstraintName();
        return name.substring(name.lastIndexOf('.') + 1).equalsIgnoreCase(EMAIL_CONSTRAINT);
    }
}
