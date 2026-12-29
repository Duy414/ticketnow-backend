package vn.ticketnow.account.user;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.SQLException;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Lỗi database không phải do uk_users_email thì không được báo là trùng email. */
@SpringBootTest
@AutoConfigureMockMvc
class RegisterDatabaseErrorTests {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    UserRepository users;

    @Test
    void loiRangBuocKhacTra500() throws Exception {
        given(users.saveAndFlush(any())).willThrow(new DataIntegrityViolationException("lỗi",
                new ConstraintViolationException("lỗi", new SQLException("lỗi"), "ck_users_role")));

        mockMvc.perform(post("/api/account/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"loi@example.com","password":"BiMat-12345","fullName":"Thử"}
                        """))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Hệ thống đang gặp lỗi. Vui lòng thử lại sau."));
    }
}
