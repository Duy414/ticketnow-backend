package vn.ticketnow.account.common;

/** Trả 401. Nội dung được gửi cho client, không đưa mật khẩu hay token vào đây. */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
