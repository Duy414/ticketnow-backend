package vn.ticketnow.account.common;

/** Trả 404, nội dung được gửi cho client. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
