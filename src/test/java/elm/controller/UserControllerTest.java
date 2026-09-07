package elm.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.AuthLoginDTO;
import elm.dto.RegisterDTO;
import elm.dto.UpdateUserDTO;
import elm.entity.User;
import elm.service.AuthService;
import elm.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("用户模块 Controller 测试")
public class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserService userService;

    @MockBean
    private AuthService authService;

    @Autowired
    private ObjectMapper objectMapper;

    // ==================== 注册 ====================

    @Test
    @DisplayName("注册成功返回 201")
    void register_成功_返回201() throws Exception {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("13800138000");
        dto.setPassword("123456");
        dto.setNickname("测试用户");
        when(userService.register(any(RegisterDTO.class))).thenReturn(Result.success(null, "注册成功"));
        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("注册成功"));
    }

    @Test
    @DisplayName("注册手机号已存在返回 409")
    void register_手机号已存在_返回409() throws Exception {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("13800138000");
        dto.setPassword("123456");
        when(userService.register(any(RegisterDTO.class))).thenThrow(new DuplicateException("手机号已被注册"));
        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("手机号已被注册"));
    }

    @Test
    @DisplayName("注册密码长度不足返回 400")
    void register_密码长度不足_返回400() throws Exception {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("13800138000");
        dto.setPassword("12345");
        when(userService.register(any(RegisterDTO.class))).thenThrow(new ParamException("密码长度必须在6-20位之间"));
        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("密码长度必须在6-20位之间"));
    }

    @Test
    @DisplayName("注册密码超长返回 400")
    void register_密码超长_返回400() throws Exception {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("13800138000");
        dto.setPassword("123456789012345678901");
        when(userService.register(any(RegisterDTO.class))).thenThrow(new ParamException("密码长度必须在6-20位之间"));
        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("密码长度必须在6-20位之间"));
    }

    // ==================== 登录 ====================

    @Test
    @DisplayName("顾客登录成功返回 200")
    void login_顾客成功_返回200() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("123456");
        when(authService.login(any(AuthLoginDTO.class))).thenReturn(Result.success(null, "登录成功"));
        mockMvc.perform(post("/api/v1/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("登录成功"));
    }

    @Test
    @DisplayName("商家登录成功返回 200")
    void login_商家成功_返回200() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("MERCHANT");
        dto.setAccount("13900139000");
        dto.setPassword("123456");
        when(authService.login(any(AuthLoginDTO.class))).thenReturn(Result.success(null, "登录成功"));
        mockMvc.perform(post("/api/v1/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("登录成功"));
    }

    @Test
    @DisplayName("登录密码错误返回 400")
    void login_密码错误_返回400() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("wrong");
        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new ParamException("手机号或密码错误"));
        mockMvc.perform(post("/api/v1/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("手机号或密码错误"));
    }

    @Test
    @DisplayName("登录用户不存在返回 404")
    void login_用户不存在_返回404() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13900139000");
        dto.setPassword("123456");
        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new NotFoundException("用户不存在"));
        mockMvc.perform(post("/api/v1/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("用户不存在"));
    }

    @Test
    @DisplayName("登录账号被禁用返回 403")
    void login_账号被禁用_返回403() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("123456");
        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new ForbiddenException("账号已被禁用"));
        mockMvc.perform(post("/api/v1/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("账号已被禁用"));
    }

    @Test
    @DisplayName("登录角色不支持返回 400")
    void login_角色不支持_返回400() throws Exception {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("UNKNOWN");
        dto.setAccount("13800138000");
        dto.setPassword("123456");
        when(authService.login(any(AuthLoginDTO.class))).thenThrow(new ParamException("不支持的登录角色"));
        mockMvc.perform(post("/api/v1/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("不支持的登录角色"));
    }

    // ==================== 个人信息 ====================

    @Test
    @DisplayName("已登录用户查询个人信息返回 200")
    void getMe_已登录_返回200() throws Exception {
        LoginUser loginUser = new LoginUser();
        loginUser.setId(1L);
        loginUser.setRole(UserRole.USER);

        User user = new User();
        user.setId(1L);
        user.setPhone("13800138000");
        user.setNickname("测试用户");
        user.setStatus(1);
        when(userService.getCurrentUser(anyLong())).thenReturn(Result.success(user));

        mockMvc.perform(get("/api/v1/users/me")
                        .requestAttr("loginUser", loginUser))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.phone").value("13800138000"))
                .andExpect(jsonPath("$.data.nickname").value("测试用户"));
    }

    @Test
    @DisplayName("未登录查询个人信息返回 401")
    void getMe_未登录_返回401() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("修改个人信息成功返回 200")
    void updateMe_修改个人信息成功_返回200() throws Exception {
        LoginUser loginUser = new LoginUser();
        loginUser.setId(1L);
        loginUser.setRole(UserRole.USER);

        UpdateUserDTO dto = new UpdateUserDTO();
        dto.setNickname("新昵称");
        when(userService.updateCurrentUser(any(UpdateUserDTO.class), anyLong())).thenReturn(Result.success(null, "修改成功"));

        mockMvc.perform(patch("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .requestAttr("loginUser", loginUser)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("修改成功"));
    }

    @Test
    @DisplayName("未登录修改个人信息返回 401")
    void updateMe_未登录_返回401() throws Exception {
        UpdateUserDTO dto = new UpdateUserDTO();
        mockMvc.perform(patch("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isUnauthorized());
    }
}