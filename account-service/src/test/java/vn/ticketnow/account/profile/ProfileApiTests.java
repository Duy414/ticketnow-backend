package vn.ticketnow.account.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/** Chạy với MySQL thật. Không dùng @Transactional vì phải thấy số lần sai có được lưu khi trả lỗi. */
@SpringBootTest(properties = "logging.level.org.springframework.web=DEBUG")
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ProfileApiTests {

    private static final String EMAIL = "an@profile-test.example";
    private static final String PASSWORD = "MatKhauCu-123";
    private static final String NEW_PASSWORD = "MatKhauMoi-456";
    private static final String PHONE_ERROR =
            "Số điện thoại phải là số di động Việt Nam gồm 10 chữ số, ví dụ 0912345678.";
    private static final String WRONG_PASSWORD_ERROR =
            "Mật khẩu hiện tại không đúng, hoặc bạn đã nhập sai quá nhiều lần.";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    String accessToken;
    Cookie session;

    @BeforeEach
    void dangNhapSan() throws Exception {
        xoaDuLieu();
        jdbc.update("""
                INSERT INTO users (email, password_hash, full_name, phone, role, created_at, updated_at)
                VALUES (?, ?, 'Nguyễn An', '0901234567', 'CUSTOMER', NOW(6), NOW(6))
                """, EMAIL, new BCryptPasswordEncoder(4).encode(PASSWORD));
        MockHttpServletResponse response = login(PASSWORD).andExpect(status().isOk()).andReturn().getResponse();
        accessToken = JsonPath.read(response.getContentAsString(), "$.accessToken");
        session = response.getCookie("refresh_token");
    }

    @AfterEach
    void xoaDuLieu() {
        for (String table : new String[] {"password_reset_tokens", "refresh_tokens"}) {
            jdbc.update("DELETE t FROM " + table + " t JOIN users u ON u.id = t.user_id WHERE u.email = ?", EMAIL);
        }
        jdbc.update("DELETE FROM users WHERE email = ?", EMAIL);
    }

    static Stream<String> apis() {
        return Stream.of("get", "put", "password");
    }

    @ParameterizedTest
    @MethodSource("apis")
    void chuaDangNhapTra401(String api) throws Exception {
        mockMvc.perform(request(api)).andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @ParameterizedTest
    @MethodSource("apis")
    void taiKhoanBiKhoaTra401NgayDuTokenConHan(String api) throws Exception {
        jdbc.update("UPDATE users SET status = 'LOCKED' WHERE email = ?", EMAIL);

        asUser(request(api)).andExpect(status().isUnauthorized());
        assertThat(user().get("full_name")).isEqualTo("Nguyễn An");
    }

    // ----- Hồ sơ -----

    @Test
    void xemHoSo() throws Exception {
        String body = asUser(get("/api/account/me")).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.fullName").value("Nguyễn An"))
                .andExpect(jsonPath("$.phone").value("0901234567"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContainIgnoringCase("password");
    }

    @Test
    void suaHoSoBoQuaEmailVaiTroTrangThai() throws Exception {
        updateProfile("""
                {"fullName":" Trần Bình ","phone":"+84901112223","email":"khac@profile-test.example",
                 "role":"ADMIN","status":"LOCKED","id":1}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Trần Bình"))
                .andExpect(jsonPath("$.phone").value("0901112223"));

        assertThat(user()).containsEntry("full_name", "Trần Bình").containsEntry("phone", "0901112223")
                .containsEntry("role", "CUSTOMER").containsEntry("status", "ACTIVE");
    }

    @Test
    void boTrongSoDienThoaiThiXoa() throws Exception {
        updateProfile("{\"fullName\":\"Nguyễn An\",\"phone\":\" \"}").andExpect(status().isOk());

        assertThat(user().get("phone")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0912345678", "0912 345 678", "0912.345.678", "0912-345-678", "+84 912 345 678",
            "84912345678"})
    void soDienThoaiDuocLamSachTruocKhiLuu(String phone) throws Exception {
        updateProfile("{\"fullName\":\"Nguyễn An\",\"phone\":\"%s\"}".formatted(phone))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("0912345678"));

        assertThat(user().get("phone")).isEqualTo("0912345678");
    }

    /** "---" là nhập sai, không được coi là bỏ trống để xóa số. */
    @ParameterizedTest
    @ValueSource(strings = {"091234567", "0212345678", "+1 5551234567", "---"})
    void soDienThoaiSaiTra400VaGiuSoCu(String phone) throws Exception {
        updateProfile("{\"fullName\":\"Nguyễn An\",\"phone\":\"%s\"}".formatted(phone))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.phone").value(PHONE_ERROR));

        assertThat(user().get("phone")).isEqualTo("0901234567");
    }

    @Test
    void hoSoSaiTra400() throws Exception {
        updateProfile("{\"fullName\":\" \",\"phone\":\"abc\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").value("Vui lòng nhập họ tên."))
                .andExpect(jsonPath("$.errors.phone").value(PHONE_ERROR));
    }

    // ----- Đổi mật khẩu -----

    @Test
    void doiMatKhauGiuPhienHienTaiHuyPhienKhac(CapturedOutput output) throws Exception {
        Cookie other = login(PASSWORD).andReturn().getResponse().getCookie("refresh_token");
        insertResetToken();

        asUser(changePassword(PASSWORD, NEW_PASSWORD).cookie(session)).andExpect(status().isNoContent());

        refresh(other).andExpect(status().isUnauthorized());
        refresh(session).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM password_reset_tokens t JOIN users u ON u.id = t.user_id
                WHERE u.email = ? AND t.used_at IS NULL
                """, Integer.class, EMAIL)).isZero();
        login(PASSWORD).andExpect(status().isUnauthorized());
        login(NEW_PASSWORD).andExpect(status().isOk());
        assertThat(output).contains("ChangePasswordRequest").doesNotContain(PASSWORD, NEW_PASSWORD);
    }

    @Test
    void khongCoCookieThiHuyMoiPhien() throws Exception {
        asUser(changePassword(PASSWORD, NEW_PASSWORD)).andExpect(status().isNoContent());

        refresh(session).andExpect(status().isUnauthorized());
    }

    @Test
    void matKhauCuSaiTra400VaKhongDoi() throws Exception {
        wrongOldPassword("sai-mat-khau");

        assertThat(user().get("failed_login_count")).isEqualTo(1);
        refresh(session).andExpect(status().isOk());
        login(PASSWORD).andExpect(status().isOk());
    }

    @Test
    void sai5LanThiMatKhauDungCungBiTuChoi() throws Exception {
        for (int i = 0; i < 5; i++) {
            wrongOldPassword("sai-mat-khau");
        }

        wrongOldPassword(PASSWORD);
        assertThat(user().get("locked_until")).isNotNull();
    }

    @Test
    void matKhauMoiTheoQuyTacDangKy() throws Exception {
        asUser(changePassword(PASSWORD, "1234567")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").value("Mật khẩu phải có ít nhất 8 ký tự."));
        asUser(changePassword(PASSWORD, "ạ".repeat(25))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").value("Mật khẩu không được dài quá 72 byte."));
        asUser(changePassword(PASSWORD, " ".repeat(8))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").value("Mật khẩu không được chỉ gồm khoảng trắng."));
        asUser(put("/api/account/me/password").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").isNotEmpty())
                .andExpect(jsonPath("$.errors.newPassword").isNotEmpty());
    }

    @Test
    void matKhauMoiCoDauCachDuocNhan() throws Exception {
        asUser(changePassword(PASSWORD, "mat khau moi")).andExpect(status().isNoContent());

        login("mat khau moi").andExpect(status().isOk());
    }

    // ----- Hàm dùng chung -----

    private static MockHttpServletRequestBuilder request(String api) {
        return switch (api) {
            case "get" -> get("/api/account/me");
            case "put" -> put("/api/account/me").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"fullName\":\"Tên Mới\"}");
            default -> changePassword(PASSWORD, NEW_PASSWORD);
        };
    }

    private static MockHttpServletRequestBuilder changePassword(String current, String next) {
        return put("/api/account/me/password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next));
    }

    private void wrongOldPassword(String password) throws Exception {
        asUser(changePassword(password, NEW_PASSWORD)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").value(WRONG_PASSWORD_ERROR));
    }

    private ResultActions updateProfile(String json) throws Exception {
        return asUser(put("/api/account/me").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions asUser(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken));
    }

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post("/api/account/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(EMAIL, password)));
    }

    private ResultActions refresh(Cookie cookie) throws Exception {
        return mockMvc.perform(post("/api/account/refresh").cookie(cookie));
    }

    private void insertResetToken() {
        jdbc.update("""
                INSERT INTO password_reset_tokens (user_id, token_hash, expires_at, created_at)
                SELECT id, REPEAT('a', 64), UTC_TIMESTAMP(6) + INTERVAL 1 DAY, UTC_TIMESTAMP(6)
                FROM users WHERE email = ?
                """, EMAIL);
    }

    private Map<String, Object> user() {
        return jdbc.queryForMap("SELECT * FROM users WHERE email = ?", EMAIL);
    }
}
