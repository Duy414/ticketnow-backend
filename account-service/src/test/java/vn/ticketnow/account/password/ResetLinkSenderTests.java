package vn.ticketnow.account.password;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.javamail.JavaMailSender;

/** Chỉ profile dev mới in link ra log. */
@ExtendWith(OutputCaptureExtension.class)
class ResetLinkSenderTests {

    private static final String LINK = "http://localhost:5173/dat-lai-mat-khau#token=abc";

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(JavaMailSender.class, () -> mailSender)
            .withUserConfiguration(DevResetLinkSender.class, SmtpResetLinkSender.class)
            .withPropertyValues("spring.mail.host=", "app.mail.from=");

    @Test
    void devInLinkRaLogVaKhongGuiMail(CapturedOutput output) {
        runner.withInitializer(c -> c.getEnvironment().addActiveProfile("dev"))
                .run(context -> context.getBean(ResetLinkSender.class).send("an@test.example", LINK));

        assertThat(output).contains(LINK);
        verifyNoInteractions(mailSender);
    }

    @Test
    void macDinhThieuCauHinhThiCanhBaoKhongInLink(CapturedOutput output) {
        runner.run(context -> context.getBean(ResetLinkSender.class).send("an@test.example", LINK));

        assertThat(output).contains("chưa đặt MAIL_HOST hoặc MAIL_FROM").doesNotContain("token=");
        verifyNoInteractions(mailSender);
    }
}
