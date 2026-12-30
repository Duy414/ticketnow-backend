package vn.ticketnow.account.password;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import jakarta.servlet.http.Cookie;

/** Chạy với MySQL thật, bộ gửi mail giả, không ở profile dev. Tự xóa dữ liệu sau mỗi test. */
@SpringBootTest(properties = {
        "spring.mail.host=smtp.test.example",
        "app.mail.from=ve@test.example",
        "app.frontend-url=http://web.test.example/",
        "logging.level.org.springframework.web=DEBUG"})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class PasswordResetApiTests {

    private static final String DOMAIN = "@reset-test.example";
    private static final String EMAIL = "an" + DOMAIN;
    private static final String PASSWORD = "MatKhauCu-123";
    private static final String NEW_PASSWORD = "MatKhauMoi-456";
    private static final String LINK = "http://web.test.example/dat-lai-mat-khau#token=";
    private static final String FORGOT_MESSAGE =
            "Nếu email này có tài khoản, bạn sẽ nhận được link đặt lại mật khẩu trong ít phút.";
    private static final String LINK_ERROR = "Link đặt lại mật khẩu không hợp lệ, đã dùng hoặc đã hết hạn.";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    @Qualifier("passwordResetExecutor")
    ThreadPoolTaskExecutor executor;

    @MockitoBean
    JavaMailSender mailSender;

    @BeforeEach
    void taoNguoiDung() {
        delete();
        insertUser(EMAIL);
    }

    @AfterEach
    void xoaDuLieu() throws Exception {
        waitForBackgroundWork();
        delete();
    }

    private void delete() {
        delete("%" + DOMAIN);
        delete("sam@example.com");
    }

    private void delete(String emailPattern) {
        for (String table : List.of("password_reset_tokens", "refresh_tokens")) {
            jdbc.update("DELETE t FROM " + table + " t JOIN users u ON u.id = t.user_id WHERE u.email LIKE ?",
                    emailPattern);
        }
        jdbc.update("DELETE FROM users WHERE email LIKE ?", emailPattern);
    }

    // ----- Quên mật khẩu -----

    @Test
    void guiLinkVaDatabaseChiLuuSha256() throws Exception {
        forgot("  AN@reset-test.example ");
        SimpleMailMessage mail = sentMails(1).getFirst();

        assertThat(mail.getTo()).containsExactly(EMAIL);
        assertThat(mail.getFrom()).isEqualTo("ve@test.example");
        assertThat(mail.getText()).contains("30 phút");

        Map<String, Object> row = jdbc.queryForMap("""
                SELECT token_hash, TIMESTAMPDIFF(SECOND, created_at, expires_at) AS giay
                FROM password_reset_tokens WHERE user_id = ?
                """, userId());
        assertThat(row.get("token_hash")).isEqualTo(sha256(token(mail)));
        assertThat(((Number) row.get("giay")).longValue()).isBetween(30 * 60L - 5, 30 * 60L);
    }

    @Test
    void emailKhongTonTaiTraGiongHetVaKhongGuiMail() throws Exception {
        String missing = forgot("khong-co" + DOMAIN);
        String existing = forgot(EMAIL);
        waitForBackgroundWork();

        assertThat(missing).isEqualTo(existing).contains(FORGOT_MESSAGE);
        assertThat(sentMails(1).getFirst().getTo()).containsExactly(EMAIL);
    }

    /** š khác s: nếu coi là một thì link của sam@ có thể tới hộp thư của người khác. */
    @Test
    void emailKhacDauKhongTaoLinkVaKhongGuiMail() throws Exception {
        insertUser("sam@example.com");

        forgot("šam@example.com");
        waitForBackgroundWork();

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM password_reset_tokens t JOIN users u ON u.id = t.user_id
                WHERE u.email = 'sam@example.com'
                """, Integer.class)).isZero();
    }

    @Test
    void guiToiEmailTrongDatabaseChuKhongPhaiEmailVuaNhap() throws Exception {
        insertUser("Binh" + DOMAIN);

        forgot("binh" + DOMAIN);

        assertThat(sentMails(1).getFirst().getTo()).containsExactly("Binh" + DOMAIN);
    }

    @Test
    void traLoiNgayKhongChoGuiMail() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(i -> release.await(10, TimeUnit.SECONDS)).when(mailSender).send(any(SimpleMailMessage.class));

        try {
            forgot(EMAIL); // Trả về được dù việc gửi mail đang bị chặn.
            verify(mailSender, timeout(5000)).send(any(SimpleMailMessage.class));
            assertThat(release.getCount()).isEqualTo(1);
        } finally {
            release.countDown();
        }
    }

    @Test
    void toiDaMotEmailMoiPhut() throws Exception {
        forgot(EMAIL);
        waitForBackgroundWork();
        forgot(EMAIL);
        waitForBackgroundWork();
        sentMails(1);

        agePasswordTokens(61);
        forgot(EMAIL);
        waitForBackgroundWork();
        sentMails(2);
    }

    @RepeatedTest(5)
    void haiYeuCauCungLucChiGuiMotEmail() throws Exception {
        runTogether(2, () -> forgot(EMAIL));
        waitForBackgroundWork();

        sentMails(1);
    }

    @Test
    void emailSaiDinhDangTra400() throws Exception {
        postJson("forgot-password", "{\"email\":\"abc\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").value("Email không đúng định dạng."));
    }

    /** Quy tắc tên miền chỉ áp dụng khi đăng ký. */
    @Test
    void emailNganCuaTaiKhoanCuVanDuocNhan() throws Exception {
        forgot("khong-co-that@a");
    }

    // ----- Đặt lại mật khẩu -----

    @Test
    void datLaiHuyMoiPhienVaXoaKhoaTam() throws Exception {
        Cookie session = login(PASSWORD).andReturn().getResponse().getCookie("refresh_token");
        jdbc.update("""
                UPDATE users SET failed_login_count = 5, locked_until = UTC_TIMESTAMP(6) + INTERVAL 1 DAY WHERE email = ?
                """, EMAIL);

        reset(requestToken(), NEW_PASSWORD).andExpect(status().isNoContent());

        mockMvc.perform(post("/api/account/refresh").cookie(session)).andExpect(status().isUnauthorized());
        login(PASSWORD).andExpect(status().isUnauthorized());
        login(NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void khongMoTaiKhoanBiAdminKhoa() throws Exception {
        jdbc.update("UPDATE users SET status = 'LOCKED' WHERE email = ?", EMAIL);

        reset(requestToken(), NEW_PASSWORD).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE email = ?", String.class, EMAIL))
                .isEqualTo("LOCKED");
        login(NEW_PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void linkHetHanTra400() throws Exception {
        String token = requestToken();
        agePasswordTokens(29 * 60);
        reset(token, "ngan").andExpect(status().isBadRequest()); // mật khẩu sai quy tắc, link chưa bị dùng
        agePasswordTokens(61);

        resetFails(token);
        login(PASSWORD).andExpect(status().isOk());
    }

    @Test
    void linkDaDungHoacLinkLaTra400() throws Exception {
        String token = requestToken();
        reset(token, NEW_PASSWORD).andExpect(status().isNoContent());

        resetFails(token);
        resetFails("khong-co-that");
        login(NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void linkMoiHuyLinkCu() throws Exception {
        String oldToken = requestToken();
        agePasswordTokens(61);
        forgot(EMAIL);
        waitForBackgroundWork();
        String newToken = token(sentMails(2).get(1));

        resetFails(oldToken);
        reset(newToken, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @RepeatedTest(5)
    void haiRequestCungMotLinkChiMotThanhCong() throws Exception {
        String token = requestToken();

        List<Integer> statuses = runTogether(2,
                () -> reset(token, NEW_PASSWORD).andReturn().getResponse().getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(204, 400);
    }

    @Test
    void matKhauMoiTheoQuyTacDangKy() throws Exception {
        String token = requestToken();

        reset(token, "1234567").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("Mật khẩu phải có ít nhất 8 ký tự."));
        reset(token, "a".repeat(73)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("Mật khẩu không được dài quá 72 byte."));
        reset(token, " ".repeat(8)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("Mật khẩu không được chỉ gồm khoảng trắng."));
        postJson("reset-password", "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.token").isNotEmpty())
                .andExpect(jsonPath("$.errors.password").value("Vui lòng nhập mật khẩu."));
        reset(token, "a".repeat(72)).andExpect(status().isNoContent());
    }

    @Test
    void matKhauMoiCoDauCachDuocNhan() throws Exception {
        reset(requestToken(), "mat khau moi").andExpect(status().isNoContent());

        login("mat khau moi").andExpect(status().isOk());
    }

    // ----- Log và health -----

    @Test
    void ngoaiDevKhongGhiLinkTokenMatKhauRaLog(CapturedOutput output) throws Exception {
        String token = requestToken();
        reset(token, "Ngan#7x").andExpect(status().isBadRequest());
        reset(token, NEW_PASSWORD).andExpect(status().isNoContent());

        assertThat(output).contains("ResetPasswordRequest"); // log chi tiết đang bật thật
        assertThat(output).doesNotContain(token, sha256(token), "dat-lai-mat-khau", NEW_PASSWORD, "Ngan#7x");
    }

    @Test
    void loiGuiMailChiGhiLoaiLoi(CapturedOutput output) throws Exception {
        doAnswer(i -> {
            throw new MailSendException("lỗi có kèm " + ((SimpleMailMessage) i.getArgument(0)).getText());
        }).when(mailSender).send(any(SimpleMailMessage.class));

        forgot(EMAIL);
        waitForBackgroundWork();

        assertThat(output).contains("MailSendException").doesNotContain("dat-lai-mat-khau", "token=");
    }

    @Test
    void healthKhongPhuThuocMail() throws Exception {
        mockMvc.perform(get("/api/account/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.mail").doesNotExist());
    }

    // ----- Hàm dùng chung -----

    private void insertUser(String email) {
        jdbc.update("""
                INSERT INTO users (email, password_hash, full_name, role, created_at, updated_at)
                VALUES (?, ?, 'Nguyễn An', 'CUSTOMER', NOW(6), NOW(6))
                """, email, new BCryptPasswordEncoder(4).encode(PASSWORD));
    }

    private String forgot(String email) throws Exception {
        return postJson("forgot-password", "{\"email\":\"" + email + "\"}")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(FORGOT_MESSAGE))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String requestToken() throws Exception {
        forgot(EMAIL);
        waitForBackgroundWork();
        return token(sentMails(1).getFirst());
    }

    private ResultActions reset(String token, String password) throws Exception {
        return postJson("reset-password", "{\"token\":\"%s\",\"password\":\"%s\"}".formatted(token, password));
    }

    private void resetFails(String token) throws Exception {
        reset(token, "MatKhauKhac-789").andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(LINK_ERROR));
    }

    private ResultActions login(String password) throws Exception {
        return postJson("login", "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(EMAIL, password));
    }

    private ResultActions postJson(String path, String json) throws Exception {
        return mockMvc.perform(post("/api/account/" + path).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private List<SimpleMailMessage> sentMails(int count) {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5000).times(count)).send(captor.capture());
        return captor.getAllValues();
    }

    private static String token(SimpleMailMessage mail) {
        String text = mail.getText();
        int start = text.indexOf(LINK);
        assertThat(start).isNotNegative();
        return text.substring(start + LINK.length()).split("\\s", 2)[0];
    }

    /** Chiếm cả hai luồng chạy nền: khi cả hai cùng tới đây thì mọi việc gửi trước đó đã xong. */
    private void waitForBackgroundWork() throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        Future<?> first = executor.submit(() -> barrier.await(10, TimeUnit.SECONDS));
        Future<?> second = executor.submit(() -> barrier.await(10, TimeUnit.SECONDS));
        first.get();
        second.get();
    }

    private void agePasswordTokens(int seconds) {
        jdbc.update("""
                UPDATE password_reset_tokens SET created_at = created_at - INTERVAL ? SECOND,
                    expires_at = expires_at - INTERVAL ? SECOND WHERE user_id = ?
                """, seconds, seconds, userId());
    }

    private long userId() {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, EMAIL);
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static <T> List<T> runTogether(int times, Callable<T> task) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(times)) {
            List<T> results = new ArrayList<>();
            for (Future<T> future : pool.invokeAll(Collections.nCopies(times, task))) {
                results.add(future.get());
            }
            return results;
        }
    }
}
