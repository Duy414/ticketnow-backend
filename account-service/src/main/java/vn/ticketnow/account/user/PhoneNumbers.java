package vn.ticketnow.account.user;

/** Quy tắc số di động Việt Nam, dùng chung cho đăng ký và sửa hồ sơ. */
public final class PhoneNumbers {

    /** Áp dụng cho số đã qua {@link #clean}. */
    public static final String MOBILE = "0[35789][0-9]{8}";
    public static final String ERROR = "Số điện thoại phải là số di động Việt Nam gồm 10 chữ số, ví dụ 0912345678.";

    private PhoneNumbers() {
    }

    /**
     * Bỏ khoảng trắng, dấu chấm và dấu gạch ngang, rồi đổi đầu +84 hoặc 84 thành 0. Bỏ trống thì trả null.
     * Chỉ có dấu, ví dụ "---", thì trả chuỗi rỗng để bị báo sai định dạng chứ không coi là bỏ trống.
     */
    public static String clean(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        return phone.replaceAll("[\\s\\p{Z}.-]", "").replaceFirst("^\\+?84([0-9]{9})$", "0$1");
    }
}
