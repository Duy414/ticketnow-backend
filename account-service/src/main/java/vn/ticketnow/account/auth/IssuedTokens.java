package vn.ticketnow.account.auth;

/** Hai token gốc vừa cấp, chỉ dùng để trả về cho client. */
record IssuedTokens(String accessToken, String refreshToken) {

    @Override
    public String toString() {
        return "IssuedTokens[***]";
    }
}
