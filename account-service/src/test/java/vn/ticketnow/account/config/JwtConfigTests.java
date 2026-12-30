package vn.ticketnow.account.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** JWT_SECRET sai thì service không khởi động, và lỗi không làm lộ giá trị. */
@ExtendWith(OutputCaptureExtension.class)
class JwtConfigTests {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(JwtConfig.class);

    @ParameterizedTest
    @CsvSource({
            "bi_mat#khong*phai!base64, JWT_SECRET không đúng định dạng Base64.",
            "bmdhbi1xdWE=, 'JWT_SECRET quá ngắn, sau khi giải mã Base64 phải có ít nhất 32 byte.'"})
    void khoaSaiThiBaoLoiKhongInGiaTri(String secret, String message, CapturedOutput output) {
        runner.withPropertyValues("app.jwt.secret=" + secret).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseMessage(message);
            assertThat(context.getStartupFailure()).hasStackTraceContaining(message);
            java.io.StringWriter trace = new java.io.StringWriter();
            context.getStartupFailure().printStackTrace(new java.io.PrintWriter(trace));
            assertThat(trace.toString()).doesNotContain(secret);
        });
        assertThat(output).doesNotContain(secret);
    }

    @Test
    void thieuKhoaThiBaoLoi() {
        runner.withPropertyValues("app.jwt.secret=").run(context ->
                assertThat(context.getStartupFailure()).hasRootCauseMessage("Chưa đặt biến JWT_SECRET."));
    }

    @Test
    void khoaDungThiKhoiDongDuoc() {
        String secret = Base64.getEncoder().encodeToString(new byte[32]);
        runner.withPropertyValues("app.jwt.secret=" + secret).run(context -> assertThat(context).hasNotFailed());
    }
}
