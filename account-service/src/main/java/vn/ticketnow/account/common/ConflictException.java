package vn.ticketnow.account.common;

/** Trả 409, nội dung được gửi cho client. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
