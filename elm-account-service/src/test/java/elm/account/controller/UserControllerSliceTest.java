package elm.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.account.service.UserService;
import elm.common.GlobalExceptionHandler;
import elm.common.UserContext;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 用户接口的兜底分支测试。
 *
 * <p>`UserControllerTest` 走的是全链路（过滤器开着），未登录请求在 LoginCheckFilter 就被拦下， Controller 里那段"上下文为空返回
 * 401"的兜底代码执行不到。这里关掉过滤器直接打 Controller， 验证过滤器万一被绕过时接口仍然拒绝，而不是拿着 null 去查库。
 */
@Import(GlobalExceptionHandler.class)
@WebMvcTest(UserController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("用户接口兜底分支 UserController")
class UserControllerSliceTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private UserService userService;

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    @Test
    @DisplayName("上下文无登录用户时查询个人信息返回 401，不查库")
    void getCurrentUser_returns401WhenContextEmpty() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.msg").value("未登录"));

        verify(userService, never()).getCurrentUser(anyLong());
    }

    @Test
    @DisplayName("上下文无登录用户时修改个人信息返回 401，不落库")
    void updateCurrentUser_returns401WhenContextEmpty() throws Exception {
        mockMvc.perform(
                        patch("/api/v1/users/me")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"nickname\":\"张三\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.msg").value("未登录"));

        verify(userService, never()).updateCurrentUser(any(), anyLong());
    }
}
