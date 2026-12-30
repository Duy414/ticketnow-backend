package vn.ticketnow.account.user;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/** Quy tắc mật khẩu dùng chung cho đăng ký, đặt lại và đổi mật khẩu. */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = NewPassword.Validator.class)
public @interface NewPassword {

    String message() default "Mật khẩu không hợp lệ.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /** Mỗi lần chỉ báo một lỗi, theo thứ tự dưới đây. Không cắt khoảng trắng của mật khẩu. */
    class Validator implements ConstraintValidator<NewPassword, String> {

        private static final int MIN_LENGTH = 8;
        /** BCrypt chỉ dùng được 72 byte đầu. */
        private static final int MAX_BYTES = 72;

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            String error = findError(value);
            if (error == null) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(error).addConstraintViolation();
            return false;
        }

        private static String findError(String value) {
            if (value == null) {
                return "Vui lòng nhập mật khẩu.";
            }
            if (!value.isEmpty() && value.chars().allMatch(Validator::isSpace)) {
                return "Mật khẩu không được chỉ gồm khoảng trắng.";
            }
            if (value.length() < MIN_LENGTH) {
                return "Mật khẩu phải có ít nhất " + MIN_LENGTH + " ký tự.";
            }
            if (value.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
                return "Mật khẩu không được dài quá " + MAX_BYTES + " byte.";
            }
            return null;
        }

        /** isWhitespace không tính dấu cách không ngắt dòng, isSpaceChar không tính tab. */
        private static boolean isSpace(int c) {
            return Character.isWhitespace(c) || Character.isSpaceChar(c);
        }
    }
}
