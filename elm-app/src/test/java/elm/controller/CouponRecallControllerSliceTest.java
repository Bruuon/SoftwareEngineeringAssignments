package elm.controller;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.UserRole;
import elm.coupon.controller.CouponRecallController;
import elm.coupon.service.CouponRecallService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CouponRecallController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("过期召回手动触发 CouponRecallController")
class CouponRecallControllerSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CouponRecallService recallService;

    @AfterEach
    void logout() {
        BaseContext.remove();
    }

    @Test
    @DisplayName("管理员触发返回 200 与召回人数")
    void trigger_returns200ForAdmin() throws Exception {
        BaseContext.setCurrentUser(new LoginUser(1L, UserRole.ADMIN));
        when(recallService.recallExpiredNewcomers()).thenReturn(3);

        mockMvc.perform(post("/api/v1/coupon-recalls"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recalled").value(3));
    }

    @Test
    @DisplayName("未登录触发召回返回 403")
    void trigger_returns403WhenAnonymous() throws Exception {
        mockMvc.perform(post("/api/v1/coupon-recalls"))
                .andExpect(status().isForbidden());

        verify(recallService, never()).recallExpiredNewcomers();
    }

    @Test
    @DisplayName("非管理员 403，不触发")
    void trigger_returns403ForOthers() throws Exception {
        BaseContext.setCurrentUser(new LoginUser(2L, UserRole.CUSTOMER));

        mockMvc.perform(post("/api/v1/coupon-recalls"))
                .andExpect(status().isForbidden());

        verify(recallService, never()).recallExpiredNewcomers();
    }
}
