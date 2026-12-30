package vn.ticketnow.account.user;

/** Làm sạch số điện thoại trước khi kiểm tra và lưu, dùng chung cho đăng ký và sửa hồ sơ. */
public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    /**
     * Bỏ khoảng trắng, dấu chấm và dấu gạch ngang. Bỏ trống thì trả null.
     * Chỉ có dấu, ví dụ "---", thì trả chuỗi rỗng để bị báo sai định dạng chứ không coi là bỏ trống.
     */
    public static String clean(String phone) {
        return phone == null || phone.isBlank() ? null : phone.replaceAll("[\\s\\p{Z}.-]", "");
    }
}
