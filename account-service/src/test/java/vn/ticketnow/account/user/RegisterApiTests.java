package vn.ticketnow.account.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Chạy với MySQL thật. Mỗi test tự rollback. Bật log DEBUG để chắc chắn mật khẩu không lọt ra log. */
@SpringBootTest(properties = "logging.level.org.springframework.web=DEBUG")
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class RegisterApiTests {

    private static final String PASSWORD = "BiMat-12345";
    private static final String PHONE_ERROR =
            "Số điện thoại phải là số di động Việt Nam gồm 10 chữ số, ví dụ 0912345678.";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void dangKyThanhCong(CapturedOutput output) throws Exception {
        register(body("  An.Nguyen@Example.COM ", PASSWORD, "Nguyễn An", "\"0901234567\""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("an.nguyen@example.com"))
                .andExpect(jsonPath("$.fullName").value("Nguyễn An"))
                .andExpect(jsonPath("$.phone").value("0901234567"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        Map<String, Object> row = findUser("an.nguyen@example.com");
        String hash = (String) row.get("password_hash");
        assertThat(hash).isNotEqualTo(PASSWORD);
        assertThat(new BCryptPasswordEncoder().matches(PASSWORD, hash)).isTrue();
        assertThat(row.get("status")).isEqualTo("ACTIVE");
        assertThat(output).doesNotContain(PASSWORD);
    }

    @Test
    void boQuaVaiTroDoClientGui() throws Exception {
        register("""
                {"email":"role@example.com","password":"%s","fullName":"Thử","role":"ADMIN"}
                """.formatted(PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));

        assertThat(findUser("role@example.com").get("role")).isEqualTo("CUSTOMER");
    }

    @Test
    void khongBatBuocSoDienThoai() throws Exception {
        register(body("nophone@example.com", PASSWORD, "Thử", "null")).andExpect(status().isCreated());

        assertThat(findUser("nophone@example.com").get("phone")).isNull();
    }

    @Test
    void trungEmailKhacHoaThuongTra409() throws Exception {
        register(body("trung@example.com", PASSWORD, "Thử", "null")).andExpect(status().isCreated());

        register(body("TRUNG@Example.com", PASSWORD, "Thử", "null"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("Email này đã được đăng ký."));
    }

    /** Ghi thẳng chữ hoa vào database, vì API tự đổi email sang chữ thường nên không thử được ràng buộc. */
    @Test
    void databaseVanCoiEmailKhacHoaThuongLaTrung() throws Exception {
        jdbc.update("""
                INSERT INTO users (email, password_hash, full_name, created_at, updated_at)
                VALUES ('HOA@Example.com', 'x', 'Thử', NOW(6), NOW(6))
                """);

        register(body("hoa@example.com", PASSWORD, "Thử", "null")).andExpect(status().isConflict());
    }

    @Test
    void emailKhacDauLaHaiTaiKhoan() throws Exception {
        register(body("jose@example.com", PASSWORD, "Thử", "null")).andExpect(status().isCreated());
        register(body("josé@example.com", PASSWORD, "Thử", "null")).andExpect(status().isCreated());

        assertThat(findUser("jose@example.com").get("email")).isEqualTo("jose@example.com");
        assertThat(findUser("josé@example.com").get("email")).isEqualTo("josé@example.com");
    }

    @ParameterizedTest
    @CsvSource({
            "0912 345 678, 0912345678",
            "0912.345.678, 0912345678",
            "0912-345-678, 0912345678",
            "0912345678, 0912345678",
            "+84912345678, 0912345678",
            "84912345678, 0912345678",
            "+84 912.345-678, 0912345678",
            "0312345678, 0312345678",
            "0512345678, 0512345678",
            "0712345678, 0712345678",
            "0812345678, 0812345678"})
    void soDienThoaiDuocLamSachTruocKhiLuu(String phone, String saved) throws Exception {
        register(body("phone@example.com", PASSWORD, "Thử", "\"" + phone + "\""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value(saved));

        assertThat(findUser("phone@example.com").get("phone")).isEqualTo(saved);
    }

    /** 9 số, 11 số, sai đầu số, số cố định, số nước ngoài, thừa số 0 sau 84, có chữ cái, chỉ có dấu. */
    @ParameterizedTest
    @ValueSource(strings = {"091234567", "0912 345 67", "09123456789", "0123456789", "0212345678", "+84212345678",
            "+1 5551234567", "+840912345678", "8491234567", "09123A5678", "0912/345/678", "0912+345678", "---"})
    void soDienThoaiSaiTra400(String phone) throws Exception {
        register(body("phone@example.com", PASSWORD, "Thử", "\"" + phone + "\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.phone").value(PHONE_ERROR));
    }

    @ParameterizedTest
    @ValueSource(strings = {"an@example.vn", "an@mail.example.com", "josé@example.com", "an@tên-miền.vn"})
    void emailCoTenMienDayDuDuocNhan(String email) throws Exception {
        register(body(email, PASSWORD, "Thử", "null")).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"khong-co-that@a", "an@localhost", "an@example.c", "an.nguyen@example"})
    void emailThieuDuoiTenMienTra400(String email) throws Exception {
        register(body(email, PASSWORD, "Thử", "null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").value("Email không đúng định dạng."));
    }

    @Test
    void emailRongVanBaoVuiLongNhap() throws Exception {
        register(body(" ", PASSWORD, "Thử", "null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").value("Vui lòng nhập email."));
    }

    /** Quy tắc tên miền chỉ áp dụng khi đăng ký. */
    @Test
    void taiKhoanCuCoEmailNganVanDangNhapDuoc() throws Exception {
        jdbc.update("""
                INSERT INTO users (email, password_hash, full_name, created_at, updated_at)
                VALUES ('cu@a', ?, 'Thử', NOW(6), NOW(6))
                """, new BCryptPasswordEncoder(4).encode(PASSWORD));

        mockMvc.perform(post("/api/account/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"cu@a\",\"password\":\"%s\"}".formatted(PASSWORD)))
                .andExpect(status().isOk());
    }

    /** Dài bao nhiêu cũng báo cùng một câu. \\u00a0 là dấu cách không ngắt dòng. */
    @ParameterizedTest
    @ValueSource(strings = {"   ", "        ", "\\t\\t\\t\\t        ", "\\u00a0\\u00a0\\u00a0\\u00a0\\u00a0\\u00a0\\u00a0\\u00a0"})
    void matKhauChiCoKhoangTrangTra400(String password) throws Exception {
        register(body("trang@example.com", password, "Thử", "null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("Mật khẩu không được chỉ gồm khoảng trắng."));
        register(body("trang@example.com", " ".repeat(73), "Thử", "null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("Mật khẩu không được chỉ gồm khoảng trắng."));
    }

    @Test
    void matKhauCoDauCachDuocNhanVaKhongBiCat() throws Exception {
        String password = " mat khau 1 ";
        register(body("cach@example.com", password, "Thử", "null")).andExpect(status().isCreated());

        String hash = (String) findUser("cach@example.com").get("password_hash");
        assertThat(new BCryptPasswordEncoder().matches(password, hash)).isTrue();
        assertThat(new BCryptPasswordEncoder().matches(password.strip(), hash)).isFalse();
    }

    @Test
    void matKhau7KyTuTra400VaKhongRaLog(CapturedOutput output) throws Exception {
        String shortPassword = "Lo#9xQz";
        String response = register(body("ngan@example.com", shortPassword, "Thử", "null"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.password").value("Mật khẩu phải có ít nhất 8 ký tự."))
                .andReturn().getResponse().getContentAsString();

        assertThat(response).doesNotContain(shortPassword);
        assertThat(output).doesNotContain(shortPassword);
    }

    @Test
    void matKhauDung72ByteDuocNhan() throws Exception {
        register(body("b72@example.com", "a".repeat(72), "Thử", "null")).andExpect(status().isCreated());
    }

    @Test
    void matKhauQua72ByteTra400() throws Exception {
        // 25 ký tự nhưng dài 75 byte UTF-8.
        register(body("b75@example.com", "ạ".repeat(25), "Thử", "null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("Mật khẩu không được dài quá 72 byte."));
    }

    @Test
    void thieuDuLieuBaoLoiTungTruong() throws Exception {
        register("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Dữ liệu gửi lên không hợp lệ."))
                .andExpect(jsonPath("$.errors.email").value("Vui lòng nhập email."))
                .andExpect(jsonPath("$.errors.password").value("Vui lòng nhập mật khẩu."))
                .andExpect(jsonPath("$.errors.fullName").value("Vui lòng nhập họ tên."))
                .andExpect(jsonPath("$.errors.phone").doesNotExist());
    }

    @Test
    void saiEmailVaSoDienThoaiTra400() throws Exception {
        register(body("khong-phai-email", PASSWORD, "Thử", "\"abc\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").value("Email không đúng định dạng."))
                .andExpect(jsonPath("$.errors.phone").value(PHONE_ERROR));
    }

    @Test
    void jsonSaiTra400VaKhongRaLog(CapturedOutput output) throws Exception {
        // Mật khẩu thiếu dấu nháy: thông báo lỗi của Jackson có chứa nguyên giá trị này.
        String response = register("{\"email\":\"a@example.com\",\"password\":LoMatKhau99}")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Nội dung gửi lên không phải JSON hợp lệ."))
                .andReturn().getResponse().getContentAsString();

        assertThat(response).doesNotContain("LoMatKhau99");
        assertThat(output).doesNotContain("LoMatKhau99");
    }

    @Test
    void chiMoPhuongThucPost() throws Exception {
        mockMvc.perform(get("/api/account/register")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CUSTOMER", "ORGANIZER", "STAFF", "ADMIN"})
    void databaseNhanDu4VaiTro(String role) {
        assertThat(insertRole(role)).isEqualTo(1);
    }

    @Test
    void databaseTuChoiVaiTroLa() {
        assertThatThrownBy(() -> insertRole("KHAC"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_users_role");
    }

    private int insertRole(String role) {
        return jdbc.update("""
                INSERT INTO users (email, password_hash, full_name, role, created_at, updated_at)
                VALUES ('vaitro@example.com', 'x', 'Thử', ?, NOW(6), NOW(6))
                """, role);
    }

    private Map<String, Object> findUser(String email) {
        return jdbc.queryForMap("SELECT * FROM users WHERE email = ?", email);
    }

    private ResultActions register(String json) throws Exception {
        return mockMvc.perform(post("/api/account/register").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String body(String email, String password, String fullName, String phoneJson) {
        return """
                {"email":"%s","password":"%s","fullName":"%s","phone":%s}
                """.formatted(email, password, fullName, phoneJson);
    }
}
