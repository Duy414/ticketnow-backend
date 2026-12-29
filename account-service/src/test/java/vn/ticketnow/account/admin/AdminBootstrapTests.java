package vn.ticketnow.account.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import jakarta.validation.Validator;
import vn.ticketnow.account.user.UserRepository;

/** Chạy với MySQL thật, mỗi test tự rollback. Email và mật khẩu ở đây là giả. */
@SpringBootTest
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class AdminBootstrapTests {

    private static final String EMAIL = "sep@bootstrap-test.example";
    private static final String PASSWORD = "MatKhauGia-789";

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    UserRepository users;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    Validator validator;

    @BeforeEach
    void chuaCoAdmin() {
        jdbc.update("UPDATE users SET role = 'CUSTOMER' WHERE role = 'ADMIN'");
    }

    @Test
    void chuaCoAdminThiTao(CapturedOutput output) {
        run(" Sep@Bootstrap-Test.example", PASSWORD);

        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM users WHERE email = ?", EMAIL);
        assertThat(row.get("role")).isEqualTo("ADMIN");
        assertThat(row.get("status")).isEqualTo("ACTIVE");
        assertThat(passwordEncoder.matches(PASSWORD, (String) row.get("password_hash"))).isTrue();
        assertThat(output).contains("Đã tạo ADMIN đầu tiên").doesNotContain(PASSWORD);
    }

    @Test
    void daCoAdminThiKhongTaoThem() {
        insert("cu@bootstrap-test.example", "ADMIN");

        run(EMAIL, PASSWORD);

        assertThat(users.findIdByEmail(EMAIL)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"'',MatKhauGia-789", "sep@bootstrap-test.example,''", "'',''"})
    void thieuBienThiBoQuaVaCanhBao(String email, String password, CapturedOutput output) {
        run(email, password);

        assertThat(adminCount()).isZero();
        assertThat(output).contains("Hãy đặt ADMIN_EMAIL và ADMIN_PASSWORD").doesNotContain(PASSWORD);
    }

    @Test
    void emailCuaNguoiKhacThiKhongNangQuyen(CapturedOutput output) {
        insert(EMAIL, "CUSTOMER");

        run(EMAIL, PASSWORD);

        assertThat(adminCount()).isZero();
        assertThat(output).contains("đã thuộc một tài khoản khác").doesNotContain(PASSWORD);
    }

    @ParameterizedTest
    @CsvSource({
            "sep@bootstrap-test.example, Ngan#7x, ít nhất 8 ký tự",
            "khong-phai-email, MatKhauGia-789, Email không đúng định dạng",
            "sep@bootstrap-test.example, Lo${khong-co}Lo, không được chứa chuỗi"})
    void giaTriSaiThiCanhBaoKhongInMatKhau(String email, String password, String warning, CapturedOutput output) {
        run(email, password);

        assertThat(adminCount()).isZero();
        assertThat(output).contains(warning).doesNotContain(password);
    }

    private void run(String email, String password) {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("app.admin.email", email).withProperty("app.admin.password", password);
        new AdminBootstrap(environment, users, passwordEncoder, validator).run(null);
    }

    private void insert(String email, String role) {
        jdbc.update("""
                INSERT INTO users (email, password_hash, full_name, role, created_at, updated_at)
                VALUES (?, 'x', 'Thử', ?, NOW(6), NOW(6))
                """, email, role);
    }

    private int adminCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE role = 'ADMIN'", Integer.class);
    }
}
