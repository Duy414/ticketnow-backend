package vn.ticketnow.account.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

import jakarta.servlet.http.Cookie;

/**
 * Chạy với MySQL thật. Không dùng @Transactional, vì phải thấy được dữ liệu nào thật sự được lưu
 * khi request trả lỗi. Dữ liệu của test được xóa sau mỗi test.
 * Bật log chi tiết để chắc chắn mật khẩu và token không lọt ra log.
 */
@SpringBootTest(properties = {
        "logging.level.org.springframework.web=DEBUG",
        "logging.level.org.springframework.security=TRACE"})
@AutoConfigureMockMvc
@Import(AuthApiTests.RoleTestController.class)
@ExtendWith(OutputCaptureExtension.class)
class AuthApiTests {

    private static final String EMAIL = "an@auth-test.example";
    private static final String PASSWORD = "BiMat-12345";
    private static final String LOGIN_ERROR =
            "Email hoặc mật khẩu không đúng, hoặc tài khoản đang bị khóa.";
    private static final String REFRESH_ERROR = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn.";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Value("${app.jwt.secret}")
    String secret;

    @BeforeEach
    void taoNguoiDung() {
        xoaDuLieu();
        jdbc.update("""
                INSERT INTO users (email, password_hash, full_name, role, created_at, updated_at)
                VALUES (?, ?, 'Nguyễn An', 'CUSTOMER', NOW(6), NOW(6))
                """, EMAIL, new BCryptPasswordEncoder(4).encode(PASSWORD));
    }

    @AfterEach
    void xoaDuLieu() {
        jdbc.update("DELETE t FROM refresh_tokens t JOIN users u ON u.id = t.user_id WHERE u.email = ?", EMAIL);
        jdbc.update("DELETE FROM users WHERE email = ?", EMAIL);
    }

    // ----- Đăng nhập -----

    @Test
    void dangNhapTraAccessTokenVaCookie() throws Exception {
        MockHttpServletResponse response = login("  AN@auth-test.example ", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn().getResponse();

        Jwt jwt = NimbusJwtDecoder.withSecretKey(key(secret)).build().decode(accessToken(response));
        assertThat(((Number) jwt.getClaim("userId")).longValue()).isEqualTo(userId());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("CUSTOMER");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
                .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/account", "Max-Age=604800");
    }

    @Test
    void databaseChiLuuSha256CuaRefreshToken() throws Exception {
        String token = refreshToken(loginOk());

        Map<String, Object> row = jdbc.queryForMap("""
                SELECT token_hash, TIMESTAMPDIFF(MINUTE, created_at, expires_at) AS phut
                FROM refresh_tokens WHERE user_id = ?
                """, userId());
        assertThat(row.get("token_hash")).isEqualTo(sha256(token));
        assertThat(((Number) row.get("phut")).longValue()).isBetween(7 * 24 * 60L - 1, 7 * 24 * 60L);
    }

    @Test
    void saiEmailVaSaiMatKhauTraGiongNhau() throws Exception {
        String wrongPassword = loginFails(EMAIL, "sai-mat-khau");
        String wrongEmail = loginFails("khong-co@auth-test.example", PASSWORD);

        assertThat(wrongPassword).isEqualTo(wrongEmail);
    }

    @Test
    void thieuDuLieuDangNhapTra400() throws Exception {
        mockMvc.perform(post("/api/account/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").value("Vui lòng nhập email."))
                .andExpect(jsonPath("$.errors.password").value("Vui lòng nhập mật khẩu."));
    }

    @Test
    void matKhauDaiHon72ByteKhongDuocCatBot() throws Exception {
        String password72 = "a".repeat(72);
        jdbc.update("UPDATE users SET password_hash = ? WHERE email = ?",
                new BCryptPasswordEncoder(4).encode(password72), EMAIL);

        loginFails(EMAIL, password72 + "b");
        login(EMAIL, password72).andExpect(status().isOk());
    }

    // ----- Khóa tạm -----

    @Test
    void sai5LanThiKhoa15Phut() throws Exception {
        for (int i = 1; i <= 4; i++) {
            loginFails(EMAIL, "sai-mat-khau");
            assertThat(failedCount()).isEqualTo(i);
        }
        assertThat(lockedMinutes()).isNull();

        loginFails(EMAIL, "sai-mat-khau");
        assertThat(failedCount()).isEqualTo(5);
        assertThat(lockedMinutes()).isNotNull();

        // Đang khóa thì mật khẩu đúng cũng không vào được.
        loginFails(EMAIL, PASSWORD);
    }

    @Test
    void hetHanKhoaThiDemLaiTuDau() throws Exception {
        for (int i = 0; i < 5; i++) {
            loginFails(EMAIL, "sai-mat-khau");
        }
        luiHanKhoa(14);
        loginFails(EMAIL, PASSWORD);
        luiHanKhoa(2);

        loginFails(EMAIL, "sai-mat-khau");
        assertThat(failedCount()).isEqualTo(1);
        login(EMAIL, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void dangNhapDungThiXoaSoLanSai() throws Exception {
        for (int i = 0; i < 4; i++) {
            loginFails(EMAIL, "sai-mat-khau");
        }
        login(EMAIL, PASSWORD).andExpect(status().isOk());

        assertThat(failedCount()).isZero();
    }

    @Test
    void nhieuLanSaiCungLucKhongDemSot() throws Exception {
        List<Integer> statuses = runTogether(4,
                () -> login(EMAIL, "sai-mat-khau").andReturn().getResponse().getStatus());

        assertThat(statuses).containsOnly(401);
        assertThat(failedCount()).isEqualTo(4);
    }

    @Test
    void taiKhoanLockedKhongDangNhapVaKhongRefreshDuoc() throws Exception {
        Cookie cookie = cookie(loginOk());
        jdbc.update("UPDATE users SET status = 'LOCKED' WHERE email = ?", EMAIL);

        loginFails(EMAIL, PASSWORD);
        refreshFails(cookie);
    }

    // ----- Refresh và đăng xuất -----

    @Test
    void refreshDoiTokenMoiVaHuyTokenCu() throws Exception {
        Cookie oldCookie = cookie(loginOk());
        jdbc.update("UPDATE users SET role = 'STAFF' WHERE email = ?", EMAIL);

        MockHttpServletResponse response = refresh(oldCookie).andExpect(status().isOk()).andReturn().getResponse();
        Cookie newCookie = cookie(response);

        assertThat(newCookie.getValue()).isNotEqualTo(oldCookie.getValue());
        assertThat(newCookie.getMaxAge()).isEqualTo(604800);
        Jwt jwt = NimbusJwtDecoder.withSecretKey(key(secret)).build().decode(accessToken(response));
        assertThat(jwt.getClaimAsString("role")).isEqualTo("STAFF");

        refreshFails(oldCookie);
        refresh(newCookie).andExpect(status().isOk());
    }

    @Test
    void haiRefreshCungLucChiMotLanThanhCong() throws Exception {
        Cookie cookie = cookie(loginOk());

        List<Integer> statuses = runTogether(2, () -> refresh(cookie).andReturn().getResponse().getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(200, 401);
    }

    @Test
    void refreshTokenHetHanThieuHoacLaTra401() throws Exception {
        Cookie cookie = cookie(loginOk());
        jdbc.update("UPDATE refresh_tokens SET expires_at = expires_at - INTERVAL 8 DAY WHERE user_id = ?", userId());

        refreshFails(cookie);
        refreshFails(new Cookie("refresh_token", "khong-co-that"));
        mockMvc.perform(post("/api/account/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(REFRESH_ERROR));
    }

    @Test
    void refreshDuocKhiClientVanGuiAccessTokenHetHan() throws Exception {
        mockMvc.perform(post("/api/account/refresh").cookie(cookie(loginOk()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sign(secret, "CUSTOMER", -60)))
                .andExpect(status().isOk());
    }

    @Test
    void dangXuatHuyTokenVaXoaCookie() throws Exception {
        Cookie cookie = cookie(loginOk());

        mockMvc.perform(post("/api/account/logout").cookie(cookie))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/api/account")));

        refreshFails(cookie);
        mockMvc.perform(post("/api/account/logout")).andExpect(status().isNoContent());
    }

    // ----- Phân quyền -----

    @Test
    void chuaDangNhap401SaiVaiTro403DungVaiTro200() throws Exception {
        mockMvc.perform(get("/api/account/test-admin"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Vui lòng đăng nhập để tiếp tục."));

        callAdmin(accessToken(loginOk()))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Bạn không có quyền thực hiện thao tác này."));

        callAdmin(sign(secret, "ADMIN", 60)).andExpect(status().isOk());
    }

    @Test
    void accessTokenHetHanHoacSaiChuKyTra401() throws Exception {
        String otherSecret = Base64.getEncoder().encodeToString("khoa-khac-0123456789-0123456789-01".getBytes());

        callAdmin(sign(secret, "ADMIN", -1)).andExpect(status().isUnauthorized());
        callAdmin(sign(otherSecret, "ADMIN", 60)).andExpect(status().isUnauthorized());
        callAdmin("khong-phai-jwt").andExpect(status().isUnauthorized());
    }

    @Test
    void khongGhiMatKhauVaTokenRaLog(CapturedOutput output) throws Exception {
        MockHttpServletResponse first = loginOk();
        MockHttpServletResponse second = refresh(cookie(first)).andReturn().getResponse();
        callAdmin(accessToken(second)).andExpect(status().isForbidden());
        String expired = sign(secret, "ADMIN", -1);
        callAdmin(expired).andExpect(status().isUnauthorized());
        loginFails(EMAIL, "Sai-Mat-Khau-99");
        refreshFails(cookie(first));
        mockMvc.perform(post("/api/account/logout").cookie(cookie(second))).andExpect(status().isNoContent());

        assertThat(output).contains("LoginRequest"); // log chi tiết đang bật thật
        assertThat(output).doesNotContain(PASSWORD, "Sai-Mat-Khau-99", secret, expired,
                accessToken(first), accessToken(second), refreshToken(first), refreshToken(second));
    }

    @Test
    void swaggerCoNutAuthorize() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.accessToken.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.accessToken.scheme").value("bearer"))
                .andExpect(jsonPath("$.security[0].accessToken").exists());
    }

    /** API chỉ có trong test, để kiểm tra phân quyền. */
    @RestController
    static class RoleTestController {

        @GetMapping("/api/account/test-admin")
        @PreAuthorize("hasRole('ADMIN')")
        String admin() {
            return "ok";
        }
    }

    // ----- Hàm dùng chung -----

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/account/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }

    private MockHttpServletResponse loginOk() throws Exception {
        return login(EMAIL, PASSWORD).andExpect(status().isOk()).andReturn().getResponse();
    }

    private String loginFails(String email, String password) throws Exception {
        return login(email, password)
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(LOGIN_ERROR))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private ResultActions refresh(Cookie cookie) throws Exception {
        return mockMvc.perform(post("/api/account/refresh").cookie(cookie));
    }

    private void refreshFails(Cookie cookie) throws Exception {
        refresh(cookie)
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(jsonPath("$.detail").value(REFRESH_ERROR));
    }

    private ResultActions callAdmin(String token) throws Exception {
        return mockMvc.perform(get("/api/account/test-admin").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private static Cookie cookie(MockHttpServletResponse response) {
        return response.getCookie("refresh_token");
    }

    private static String refreshToken(MockHttpServletResponse response) {
        return cookie(response).getValue();
    }

    private static String accessToken(MockHttpServletResponse response) throws Exception {
        return JsonPath.read(response.getContentAsString(), "$.accessToken");
    }

    private long userId() {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, EMAIL);
    }

    private int failedCount() {
        return jdbc.queryForObject("SELECT failed_login_count FROM users WHERE email = ?", Integer.class, EMAIL);
    }

    private Object lockedMinutes() {
        return jdbc.queryForMap("SELECT locked_until FROM users WHERE email = ?", EMAIL).get("locked_until");
    }

    private void luiHanKhoa(int minutes) {
        jdbc.update("UPDATE users SET locked_until = locked_until - INTERVAL ? MINUTE WHERE email = ?", minutes, EMAIL);
    }

    private static SecretKeySpec key(String base64) {
        return new SecretKeySpec(Base64.getDecoder().decode(base64), "HmacSHA256");
    }

    private static String sign(String base64, String role, long secondsToLive) {
        Instant expiresAt = Instant.now().plusSeconds(secondsToLive);
        JwtClaimsSet claims = JwtClaimsSet.builder().subject("1").claim("userId", 1L).claim("role", role)
                .issuedAt(expiresAt.minusSeconds(900)).expiresAt(expiresAt).build();
        return new NimbusJwtEncoder(new ImmutableSecret<>(key(base64)))
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static <T> List<T> runTogether(int times, Callable<T> task) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(times)) {
            List<T> results = new ArrayList<>();
            for (Future<T> future : pool.invokeAll(java.util.Collections.nCopies(times, task))) {
                results.add(future.get());
            }
            return results;
        }
    }
}
