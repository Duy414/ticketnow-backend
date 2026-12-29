package vn.ticketnow.account.common;

/** Trả 400, nội dung được gửi cho client. field là trường bị sai. */
public class BadRequestException extends RuntimeException {

    private final String field;

    public BadRequestException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
