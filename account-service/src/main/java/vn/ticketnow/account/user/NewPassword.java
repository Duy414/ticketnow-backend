package vn.ticketnow.account.user;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Quy tắc mật khẩu dùng chung cho đăng ký, đặt lại và đổi mật khẩu. */
@NotNull(message = "Vui lòng nhập mật khẩu.")
@Size(min = 8, message = "Mật khẩu phải có ít nhất 8 ký tự.")
@MaxBytes(value = 72, message = "Mật khẩu không được dài quá 72 byte.")
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
public @interface NewPassword {

    String message() default "Mật khẩu không hợp lệ.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
