package vn.ticketnow.account.password;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Gửi link qua SMTP. Không ghi link hay nội dung lỗi ra log, vì lỗi có thể kèm nội dung mail. */
@Component
@Profile("!dev")
class SmtpResetLinkSender implements ResetLinkSender {

    private static final Logger log = LoggerFactory.getLogger(SmtpResetLinkSender.class);

    private final JavaMailSender mailSender;
    private final String from;
    private final boolean configured;

    SmtpResetLinkSender(JavaMailSender mailSender, @Value("${spring.mail.host}") String host,
            @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
        this.configured = !host.isBlank() && !from.isBlank();
        if (!configured) {
            log.warn("Chưa đặt MAIL_HOST hoặc MAIL_FROM nên chưa gửi được email đặt lại mật khẩu.");
        }
    }

    @Override
    public void send(String email, String link) {
        if (!configured) {
            log.warn("Không gửi được email đặt lại mật khẩu: chưa đặt MAIL_HOST hoặc MAIL_FROM.");
            return;
        }
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(from);
        mail.setTo(email);
        mail.setSubject("Đặt lại mật khẩu TicketNow");
        mail.setText("""
                Chào bạn,

                Bấm vào link sau để đặt lại mật khẩu. Link có hạn 30 phút và chỉ dùng được một lần:

                %s

                Nếu bạn không yêu cầu, hãy bỏ qua email này. Mật khẩu của bạn vẫn giữ nguyên.
                """.formatted(link));
        try {
            mailSender.send(mail);
        } catch (MailException e) {
            log.error("Không gửi được email đặt lại mật khẩu: {}", e.getClass().getSimpleName());
        }
    }
}
