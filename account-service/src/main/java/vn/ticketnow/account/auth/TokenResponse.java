package vn.ticketnow.account.auth;

/** expiresIn tính bằng giây. */
public record TokenResponse(String accessToken, String tokenType, long expiresIn) {

    /** Che token, vì Spring in đối tượng này ra log khi bật DEBUG. */
    @Override
    public String toString() {
        return "TokenResponse[accessToken=***, expiresIn=" + expiresIn + "]";
    }
}
