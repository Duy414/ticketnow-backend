package vn.ticketnow.account.password;

/** Gửi link đặt lại mật khẩu cho người dùng. */
interface ResetLinkSender {

    void send(String email, String link);
}
