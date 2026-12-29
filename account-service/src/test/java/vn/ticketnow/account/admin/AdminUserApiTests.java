package vn.ticketnow.account.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import jakarta.servlet.http.Cookie;

/** Chạy với MySQL thật, không dùng @Transactional vì có test nhiều request cùng lúc. Tự xóa dữ liệu sau mỗi test. */
@SpringBootTest
@AutoConfigureMockMvc
class AdminUserApiTests {

    private static final String DOMAIN = "@admin-test.example";
    private static final String PASSWORD = "BiMat-12345";
    private static final String HASH = new BCryptPasswordEncoder(4).encode(PASSWORD);

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtEncoder jwtEncoder;

    long adminId;
    long userId;

    @BeforeEach
    void taoDuLieu() {
        xoaDuLieu();
        adminId = insertUser("admin", "Quản Trị", "ADMIN");
        userId = insertUser("khach", "Nguyễn Văn Khách", "CUSTOMER");
    }

    @AfterEach
    void xoaDuLieu() {
        jdbc.update("DELETE t FROM refresh_tokens t JOIN users u ON u.id = t.user_id WHERE u.email LIKE ?",
                "%" + DOMAIN);
        jdbc.update("DELETE FROM users WHERE email LIKE ?", "%" + DOMAIN);
    }

    // ----- 401, 403, 200 cho từng API -----

    static Stream<String> apis() {
        return Stream.of("list", "role", "status");
    }

    static Stream<Arguments> apisAndOtherRoles() {
        return apis().flatMap(api -> Stream.of("CUSTOMER", "ORGANIZER", "STAFF").map(r -> Arguments.of(api, r)));
    }

    @ParameterizedTest
    @MethodSource("apis")
    void khongTokenTra401(String api) throws Exception {
        mockMvc.perform(request(api))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertUnchanged();
    }

    @ParameterizedTest
    @MethodSource("apisAndOtherRoles")
    void vaiTroKhacTra403(String api, String role) throws Exception {
        long id = insertUser("nguoi-goi", "Người Gọi", role);

        mockMvc.perform(request(api).header(HttpHeaders.AUTHORIZATION, bearer(id, role)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertUnchanged();
    }

    @ParameterizedTest
    @MethodSource("apis")
    void adminThanhCongVaKhongLoMatKhau(String api) throws Exception {
        String body = asAdmin(request(api)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("khach" + DOMAIN).doesNotContain(HASH).doesNotContainIgnoringCase("password");
    }

    @ParameterizedTest
    @MethodSource("apis")
    void adminVuaBiHaQuyenHoacKhoaMatQuyenNgay(String api) throws Exception {
        jdbc.update("UPDATE users SET role = 'STAFF' WHERE id = ?", adminId);
        asAdmin(request(api)).andExpect(status().isForbidden());

        jdbc.update("UPDATE users SET role = 'ADMIN', status = 'LOCKED' WHERE id = ?", adminId);
        asAdmin(request(api)).andExpect(status().isForbidden());
        assertUnchanged();
    }

    // ----- Danh sách -----

    @Test
    void phanTrangMoiNhatTruoc() throws Exception {
        list("?search=" + DOMAIN + "&size=1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(userId))
                .andExpect(jsonPath("$.items[0].fullName").value("Nguyễn Văn Khách"))
                .andExpect(jsonPath("$.items[0].role").value("CUSTOMER"))
                .andExpect(jsonPath("$.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.items[0].createdAt").isString())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));
        list("?search=" + DOMAIN + "&size=1&page=1").andExpect(jsonPath("$.items[0].id").value(adminId));
    }

    @Test
    void timTheoEmailHoacTenVaLocVaiTro() throws Exception {
        list("?search=KHACH@admin-test").andExpect(jsonPath("$.items[*].id", contains((int) userId)));
        list("?search=văn khách").andExpect(jsonPath("$.items[0].id").value(userId));
        list("?role=ADMIN&search=" + DOMAIN).andExpect(jsonPath("$.items[*].id", contains((int) adminId)));
        list("?role=STAFF&search=" + DOMAIN).andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void kyTuDaiDienDuocTimNhuChuThuong() throws Exception {
        long percent = insertUser("p1", "Giảm 50% Zqx", "CUSTOMER");
        long underscore = insertUser("p2", "a_b Zqx", "CUSTOMER");
        long exclamation = insertUser("p3", "Chào! Zqx", "CUSTOMER");
        long backslash = insertUser("p4", "c\\d Zqx", "CUSTOMER");
        insertUser("p5", "Giảm 500 Zqx", "CUSTOMER");
        insertUser("p6", "axb Zqx", "CUSTOMER");

        listParam("50% Zqx").andExpect(jsonPath("$.items[*].id", contains((int) percent)));
        listParam("a_b Zqx").andExpect(jsonPath("$.items[*].id", contains((int) underscore)));
        listParam("o! Zqx").andExpect(jsonPath("$.items[*].id", contains((int) exclamation)));
        listParam("c\\d Zqx").andExpect(jsonPath("$.items[*].id", contains((int) backslash)));
        listParam("%Zqx").andExpect(jsonPath("$.items", hasSize(0)));
    }

    @ParameterizedTest
    @CsvSource({"?size=0,size", "?size=101,size", "?page=-1,page", "?page=99999999,page", "?page=abc,page",
            "?role=BOSS,role"})
    void thamSoSaiTra400(String query, String field) throws Exception {
        list(query).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors." + field).isNotEmpty());
    }

    @Test
    void toiDa100DongMoiTrang() throws Exception {
        list("?size=100").andExpect(status().isOk());
    }

    // ----- Đổi vai trò, khóa, mở khóa -----

    @Test
    void doiVaiTroHuyMoiRefreshToken() throws Exception {
        Cookie first = login("khach");
        Cookie second = login("khach");
        Cookie admin = login("admin");

        changeRole(userId, "ORGANIZER").andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ORGANIZER"));

        assertThat(column(userId, "role")).isEqualTo("ORGANIZER");
        refresh(first).andExpect(status().isUnauthorized());
        refresh(second).andExpect(status().isUnauthorized());
        refresh(admin).andExpect(status().isOk());
    }

    @Test
    void khoaHuyRefreshTokenVaMoKhoaDangNhapLaiDuoc() throws Exception {
        login("khach");
        changeStatus(userId, "LOCKED").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("LOCKED"));
        assertThat(activeTokens(userId)).isZero();
        tryLogin("khach").andExpect(status().isUnauthorized());

        changeStatus(userId, "ACTIVE").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        login("khach");
    }

    @Test
    void moKhoaXoaLuonKhoaTam() throws Exception {
        jdbc.update("""
                UPDATE users SET failed_login_count = 5, locked_until = UTC_TIMESTAMP(6) + INTERVAL 1 DAY WHERE id = ?
                """, userId);
        list("?search=khach" + DOMAIN).andExpect(jsonPath("$.items[0].lockedUntil").isString());
        tryLogin("khach").andExpect(status().isUnauthorized());

        changeStatus(userId, "ACTIVE").andExpect(jsonPath("$.lockedUntil").isEmpty());
        login("khach");
    }

    @Test
    void khongTuKhoaHayTuHaQuyen() throws Exception {
        insertUser("admin2", "Quản Trị Hai", "ADMIN");

        changeRole(adminId, "STAFF").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Bạn không thể tự hạ quyền của mình."));
        changeStatus(adminId, "LOCKED").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Bạn không thể tự khóa tài khoản của mình."));

        assertThat(column(adminId, "role")).isEqualTo("ADMIN");
        assertThat(column(adminId, "status")).isEqualTo("ACTIVE");
    }

    @RepeatedTest(5)
    void haiAdminHaQuyenHoacKhoaNhauCungLuc() throws Exception {
        long secondId = insertUser("admin2", "Quản Trị Hai", "ADMIN");

        List<Integer> statuses = runTogether(
                () -> send(patchRole(secondId, "STAFF"), adminId),
                () -> send(patchStatus(adminId, "LOCKED"), secondId));

        assertThat(statuses).containsOnlyOnce(200);
        assertThat(statuses).containsAnyOf(403, 409);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE' AND id IN (?, ?)
                """, Integer.class, adminId, secondId)).isEqualTo(1);
    }

    @RepeatedTest(5)
    void refreshCungLucDoiVaiTroKhongLotTokenMoi() throws Exception {
        Cookie cookie = login("khach");

        List<Integer> statuses = runTogether(
                () -> send(patchRole(userId, "STAFF"), adminId),
                () -> refresh(cookie).andReturn().getResponse().getStatus());

        assertThat(statuses.get(0)).isEqualTo(200);
        assertThat(statuses.get(1)).isIn(200, 401);
        assertThat(activeTokens(userId)).isZero();
    }

    @Test
    void khongCoNguoiDungTra404() throws Exception {
        changeRole(Long.MAX_VALUE, "STAFF").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Không tìm thấy người dùng."));
        changeStatus(Long.MAX_VALUE, "LOCKED").andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"role\":null}", "{\"role\":\"BOSS\"}", "{\"role\":3}", "{\"role\":\"\"}"})
    void vaiTroSaiTra400(String body) throws Exception {
        asAdmin(patch("/api/account/admin/users/{id}/role", userId)
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.role").isNotEmpty());
        assertUnchanged();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"status\":\"XOA\"}", "{\"status\":1}"})
    void trangThaiSaiTra400(String body) throws Exception {
        asAdmin(patch("/api/account/admin/users/{id}/status", userId)
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").isNotEmpty());
        assertUnchanged();
    }

    // ----- Hàm dùng chung -----

    private MockHttpServletRequestBuilder request(String api) {
        return switch (api) {
            case "list" -> get("/api/account/admin/users").param("search", "khach" + DOMAIN);
            case "role" -> patchRole(userId, "STAFF");
            default -> patchStatus(userId, "LOCKED");
        };
    }

    private static MockHttpServletRequestBuilder patchRole(long id, String role) {
        return patch("/api/account/admin/users/{id}/role", id)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"" + role + "\"}");
    }

    private static MockHttpServletRequestBuilder patchStatus(long id, String status) {
        return patch("/api/account/admin/users/{id}/status", id)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}");
    }

    private ResultActions changeRole(long id, String role) throws Exception {
        return asAdmin(patchRole(id, role));
    }

    private ResultActions changeStatus(long id, String status) throws Exception {
        return asAdmin(patchStatus(id, status));
    }

    private ResultActions list(String query) throws Exception {
        return asAdmin(get("/api/account/admin/users" + query));
    }

    private ResultActions listParam(String search) throws Exception {
        return asAdmin(get("/api/account/admin/users").param("search", search));
    }

    private ResultActions asAdmin(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(adminId, "ADMIN")));
    }

    private int send(MockHttpServletRequestBuilder request, long callerId) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(callerId, "ADMIN")))
                .andReturn().getResponse().getStatus();
    }

    private String bearer(long id, String role) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(Long.toString(id)).claim("userId", id)
                .claim("role", role).issuedAt(now).expiresAt(now.plusSeconds(60)).build();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private ResultActions tryLogin(String name) throws Exception {
        return mockMvc.perform(post("/api/account/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(name + DOMAIN, PASSWORD)));
    }

    private Cookie login(String name) throws Exception {
        return tryLogin(name).andExpect(status().isOk()).andReturn().getResponse().getCookie("refresh_token");
    }

    private ResultActions refresh(Cookie cookie) throws Exception {
        return mockMvc.perform(post("/api/account/refresh").cookie(cookie));
    }

    private long insertUser(String name, String fullName, String role) {
        jdbc.update("""
                INSERT INTO users (email, password_hash, full_name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, NOW(6), NOW(6))
                """, name + DOMAIN, HASH, fullName, role);
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, name + DOMAIN);
    }

    private Object column(long id, String name) {
        return jdbc.queryForMap("SELECT * FROM users WHERE id = ?", id).get(name);
    }

    private int activeTokens(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NULL",
                Integer.class, id);
    }

    private void assertUnchanged() {
        assertThat(column(userId, "role")).isEqualTo("CUSTOMER");
        assertThat(column(userId, "status")).isEqualTo("ACTIVE");
    }

    @SafeVarargs
    private static <T> List<T> runTogether(Callable<T>... tasks) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(tasks.length)) {
            List<T> results = new ArrayList<>();
            for (Future<T> future : pool.invokeAll(List.of(tasks))) {
                results.add(future.get());
            }
            return results;
        }
    }
}
