package elm.account.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.account.dto.AuthLoginDTO;
import elm.account.dto.ChangePasswordDTO;
import elm.account.service.AuthService;
import elm.common.LoginUser;
import elm.common.UserRole;
import elm.common.auth.IdentityHeaders;
import elm.common.auth.JwtTokens;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Duration;

@WebMvcTest(AuthController.class)
@Import({AuthControllerTest.Tokens.class, elm.common.GlobalExceptionHandler.class})
@AutoConfigureMockMvc
@DisplayName("认证模块 Controller 测试")
public class AuthControllerTest {

    @TestConfiguration
    static class Tokens {

        @Bean
        JwtTokens tokens() {
            return new JwtTokens(
                    "test-secret-for-login-with-at-least-32-bytes",
                    Clock.systemUTC(),
                    Duration.ofMinutes(30));
        }
    }

    @Autowired private MockMvc mockMvc;

    @MockBean private AuthService authService;

    @Autowired private ObjectMapper objectMapper;

    @Test
    @DisplayName("顾客登录成功返回 200")
    void login_顾客成功_返回200() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("123456");

        LoginUser loginUser = new LoginUser(1L, UserRole.CUSTOMER);
        when(authService.login(any(AuthLoginDTO.class))).thenReturn(loginUser);

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("登录成功"))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.role").value("CUSTOMER"))
                .andExpect(
                        header().string("Set-Cookie", containsString(JwtTokens.COOKIE_NAME + "=")))
                .andExpect(header().string("Set-Cookie", containsString("HttpOnly")));
    }

    @Test
    @DisplayName("商家登录暂未实现返回 400")
    void login_商家未实现_返回400() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("MERCHANT");
        dto.setAccount("13900139000");
        dto.setPassword("123456");

        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new ParamException("当前仅支持顾客登录"));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("当前仅支持顾客登录"));
    }

    @Test
    @DisplayName("管理员登录暂未实现返回 400")
    void login_管理员未实现_返回400() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("ADMIN");
        dto.setAccount("admin");
        dto.setPassword("123456");

        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new ParamException("当前仅支持顾客登录"));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("当前仅支持顾客登录"));
    }

    @Test
    @DisplayName("登录角色为空返回 400")
    void login_角色为空_返回400() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("");
        dto.setAccount("13800138000");
        dto.setPassword("123456");

        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new ParamException("登录角色不能为空"));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("登录角色不能为空"));
    }

    @Test
    @DisplayName("登录角色不支持返回 400")
    void login_角色不支持_返回400() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("UNKNOWN");
        dto.setAccount("13800138000");
        dto.setPassword("123456");

        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new ParamException("不支持的登录角色"));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("不支持的登录角色"));
    }

    @Test
    @DisplayName("账号为空返回 400")
    void login_账号为空_返回400() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("");
        dto.setPassword("123456");

        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new ParamException("账号不能为空"));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("账号不能为空"));
    }

    @Test
    @DisplayName("密码为空返回 400")
    void login_密码为空_返回400() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("");

        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new ParamException("密码不能为空"));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("密码不能为空"));
    }

    @Test
    @DisplayName("用户不存在返回 404")
    void login_用户不存在_返回404() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13900139000");
        dto.setPassword("123456");

        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new NotFoundException("用户不存在"));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("用户不存在"));
    }

    @Test
    @DisplayName("密码错误返回 400")
    void login_密码错误_返回400() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("wrong");

        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new ParamException("手机号或密码错误"));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("手机号或密码错误"));
    }

    @Test
    @DisplayName("账号被禁用返回 403")
    void login_账号被禁用_返回403() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("123456");

        when(authService.login(any(AuthLoginDTO.class)))
                .thenThrow(new ForbiddenException("账号已被禁用"));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("账号已被禁用"))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    @DisplayName("已登录用户修改密码成功返回 200 并清除登录 Cookie")
    void changePassword_success_returns200AndClearsCookie() throws Exception {
        ChangePasswordDTO dto = new ChangePasswordDTO();
        dto.setOldPassword("old123456");
        dto.setNewPassword("new654321");

        mockMvc.perform(
                        put("/api/v1/auth/password")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, "CUSTOMER")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("密码修改成功"))
                .andExpect(
                        header().string("Set-Cookie", containsString(JwtTokens.COOKIE_NAME + "=")))
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));

        verify(authService).changePassword(any(LoginUser.class), any(ChangePasswordDTO.class));
    }

    @Test
    @DisplayName("未登录修改密码返回 401")
    void changePassword_unauthenticated_returns401() throws Exception {
        ChangePasswordDTO dto = new ChangePasswordDTO();
        dto.setOldPassword("old123456");
        dto.setNewPassword("new654321");

        mockMvc.perform(
                        put("/api/v1/auth/password")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("未登录"));
    }

    @Test
    @DisplayName("修改密码原密码错误返回 400")
    void changePassword_wrongOldPassword_returns400() throws Exception {
        ChangePasswordDTO dto = new ChangePasswordDTO();
        dto.setOldPassword("wrong");
        dto.setNewPassword("new654321");

        doThrow(new ParamException("原密码错误"))
                .when(authService)
                .changePassword(any(LoginUser.class), any(ChangePasswordDTO.class));

        mockMvc.perform(
                        put("/api/v1/auth/password")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, "CUSTOMER")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("原密码错误"))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }
}
