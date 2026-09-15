package elm.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.AuthLoginDTO;
import elm.service.AuthService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("认证模块 Controller 测试")
public class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthService authService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("顾客登录成功返回 200")
    void login_顾客成功_返回200() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("123456");

        LoginUser loginUser = new LoginUser(1L, UserRole.CUSTOMER);
        when(authService.login(any(AuthLoginDTO.class)))
                .thenReturn(Result.success(loginUser, "登录成功"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("登录成功"))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.role").value("CUSTOMER"));
    }

    @Test
    @DisplayName("Service 返回失败结果时不写 session")
    void login_doesNotBindSessionWhenFailed() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("123456");

        when(authService.login(any(AuthLoginDTO.class)))
                .thenReturn(Result.error("账号或密码错误"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(request().sessionAttributeDoesNotExist("loginUser"));
    }

    @Test
    @DisplayName("Service 返回成功但没有用户数据时也不写 session")
    void login_doesNotBindSessionWhenDataNull() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("123456");

        when(authService.login(any(AuthLoginDTO.class)))
                .thenReturn(Result.success(null, "登录成功"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(request().sessionAttributeDoesNotExist("loginUser"));
    }

    @Test
    @DisplayName("商家登录暂未实现返回 400")
    void login_商家未实现_返回400() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("MERCHANT");
        dto.setAccount("13900139000");
        dto.setPassword("123456");

        when(authService.login(any(AuthLoginDTO.class)))
                .thenThrow(new ParamException("当前仅支持顾客登录"));

        mockMvc.perform(post("/api/v1/auth/login")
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

        when(authService.login(any(AuthLoginDTO.class)))
                .thenThrow(new ParamException("当前仅支持顾客登录"));

        mockMvc.perform(post("/api/v1/auth/login")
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

        when(authService.login(any(AuthLoginDTO.class)))
                .thenThrow(new ParamException("登录角色不能为空"));

        mockMvc.perform(post("/api/v1/auth/login")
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

        when(authService.login(any(AuthLoginDTO.class)))
                .thenThrow(new ParamException("不支持的登录角色"));

        mockMvc.perform(post("/api/v1/auth/login")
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

        when(authService.login(any(AuthLoginDTO.class)))
                .thenThrow(new ParamException("账号不能为空"));

        mockMvc.perform(post("/api/v1/auth/login")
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

        when(authService.login(any(AuthLoginDTO.class)))
                .thenThrow(new ParamException("密码不能为空"));

        mockMvc.perform(post("/api/v1/auth/login")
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

        when(authService.login(any(AuthLoginDTO.class)))
                .thenThrow(new NotFoundException("用户不存在"));

        mockMvc.perform(post("/api/v1/auth/login")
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

        when(authService.login(any(AuthLoginDTO.class)))
                .thenThrow(new ParamException("手机号或密码错误"));

        mockMvc.perform(post("/api/v1/auth/login")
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

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("账号已被禁用"));
    }
}