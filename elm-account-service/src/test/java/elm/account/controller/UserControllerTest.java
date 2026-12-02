package elm.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.account.dto.RegisterDTO;
import elm.account.dto.UpdateUserDTO;
import elm.account.dto.UserResponseDTO;
import elm.account.service.UserService;
import elm.common.GlobalExceptionHandler;
import elm.common.UserContext;
import elm.common.exception.DuplicateException;
import elm.common.exception.ParamException;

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

@Import(GlobalExceptionHandler.class)
@WebMvcTest(UserController.class)
@AutoConfigureMockMvc
@DisplayName("用户模块 Controller 测试")
public class UserControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private UserService userService;

    @Autowired private ObjectMapper objectMapper;

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    // ==================== 注册 ====================

    @Test
    @DisplayName("注册成功返回 201")
    void register_成功_返回201() throws Exception {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("13800138000");
        dto.setPassword("123456");
        dto.setNickname("测试用户");

        mockMvc.perform(
                        post("/api/v1/users")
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

        org.mockito.Mockito.doThrow(new DuplicateException("手机号已被注册"))
                .when(userService)
                .register(any(RegisterDTO.class));

        mockMvc.perform(
                        post("/api/v1/users")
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

        org.mockito.Mockito.doThrow(new ParamException("密码长度必须在6-20位之间"))
                .when(userService)
                .register(any(RegisterDTO.class));

        mockMvc.perform(
                        post("/api/v1/users")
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

        org.mockito.Mockito.doThrow(new ParamException("密码长度必须在6-20位之间"))
                .when(userService)
                .register(any(RegisterDTO.class));

        mockMvc.perform(
                        post("/api/v1/users")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("密码长度必须在6-20位之间"));
    }

    // ==================== 个人信息 ====================

    @Test
    @DisplayName("已登录用户查询个人信息返回 200")
    void getMe_已登录_返回200() throws Exception {

        UserResponseDTO dto = new UserResponseDTO();
        dto.setId(1L);
        dto.setPhone("13800138000");
        dto.setNickname("测试用户");
        dto.setStatus(1);

        when(userService.getCurrentUser(anyLong())).thenReturn(dto);

        mockMvc.perform(
                        get("/api/v1/users/me")
                                .header("X-User-Id", "1")
                                .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.phone").value("13800138000"))
                .andExpect(jsonPath("$.data.nickname").value("测试用户"));
    }

    @Test
    @DisplayName("未登录查询个人信息返回 401")
    void getMe_未登录_返回401() throws Exception {
        // UserContext 中没有 LoginUser
        mockMvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("修改个人信息成功返回 200")
    void updateMe_修改个人信息成功_返回200() throws Exception {

        UpdateUserDTO dto = new UpdateUserDTO();
        dto.setNickname("新昵称");

        mockMvc.perform(
                        patch("/api/v1/users/me")
                                .header("X-User-Id", "1")
                                .header("X-User-Role", "CUSTOMER")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("修改成功"));
    }

    @Test
    @DisplayName("未登录修改个人信息返回 401")
    void updateMe_未登录_返回401() throws Exception {
        UpdateUserDTO dto = new UpdateUserDTO();
        dto.setNickname("新昵称");

        mockMvc.perform(
                        patch("/api/v1/users/me")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isUnauthorized());
    }
}
