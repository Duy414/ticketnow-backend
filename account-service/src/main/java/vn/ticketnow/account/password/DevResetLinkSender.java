package vn.ticketnow.account.password;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Chỉ có ở profile dev: in link ra log thay cho gửi mail. */
@Component
@Profile("dev")
class DevResetLinkSender implements ResetLinkSender {

    private static final Logger log = LoggerFactory.getLogger(DevResetLinkSender.class);

    @Override
    public void send(String email, String link) {
        log.info("[dev] Link đặt lại mật khẩu của {}: {}", email, link);
    }
}
