package vn.ticketnow.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Chạy cả ứng dụng với MySQL và Redis thật trên máy, dùng database riêng ticketnow_booking_test. */
@SpringBootTest
@AutoConfigureMockMvc
class BookingServiceApplicationTests {

    @Autowired
    MockMvc mockMvc;

    @Test
    void healthBaoMysqlVaRedisHoatDong() throws Exception {
        mockMvc.perform(get("/api/booking/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(jsonPath("$.components.redis.status").value("UP"));
    }

    @Test
    void apiKhacBiChanKhiChuaDangNhap() throws Exception {
        mockMvc.perform(get("/api/booking/bat-ky")).andExpect(status().isUnauthorized());
    }
}
