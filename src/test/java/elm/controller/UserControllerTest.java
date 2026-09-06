package elm.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.LoginDTO;
import elm.dto.RegisterDTO;
import elm.dto.UpdateUserDTO;
import elm.entity.User;
import elm.filter.LoginCheckFilter;
import elm.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = UserController.class)
@Import(LoginCheckFilter.class)
@DisplayName("UserController 测试")
public class UserControllerTest 
{

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserService userService;

    @Autowired
    private ObjectMapper objectMapper;

    // ==================== 注册 ====================

    @Test
    @DisplayName("注册成功返回 201")
    void register_成功_返回201() throws Exception 
    {
        RegisterDTO dto = new RegisterDTO();
        dto.setUsername("testuser");
        dto.setPassword("123456");
        dto.setPhone("13800138000");

        when(userService.register(any())).thenReturn(Result.success("注册成功"));

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("注册成功"));
    }

    @Test
    @DisplayName("注册用户名已存在返回 409")
    void register_用户名已存在_返回409() throws Exception 
    {
        RegisterDTO dto = new RegisterDTO();
        dto.setUsername("existing");
        dto.setPassword("123456");

        when(userService.register(any())).thenThrow(new DuplicateException("用户名已存在"));

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("用户名已存在"));
    }

    @Test
    @DisplayName("注册手机号已存在返回 409")
    void register_手机号已存在_返回409() throws Exception 
    {
        RegisterDTO dto = new RegisterDTO();
        dto.setUsername("testuser");
        dto.setPassword("123456");
        dto.setPhone("13800138000");

        when(userService.register(any())).thenThrow(new DuplicateException("手机号已被注册"));

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("手机号已被注册"));
    }

    @Test
    @DisplayName("注册密码长度不足返回 400")
    void register_密码长度不足_返回400() throws Exception 
    {
        RegisterDTO dto = new RegisterDTO();
        dto.setUsername("testuser");
        dto.setPassword("12345");
        dto.setPhone("13800138000");

        when(userService.register(any())).thenThrow(new ParamException("密码长度必须在6-20位之间"));

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("密码长度必须在6-20位之间"));
    }

    // ==================== 登录 ====================

    @Test
    @DisplayName("登录成功返回 200")
    void login_成功_返回200() throws Exception 
    {
        LoginDTO dto = new LoginDTO();
        dto.setUsername("testuser");
        dto.setPassword("123456");

        when(userService.login(any())).thenReturn(Result.success("登录成功"));

        mockMvc.perform(post("/api/v1/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("登录成功"));
    }

    @Test
    @DisplayName("登录密码错误返回 400")
    void login_密码错误_返回400() throws Exception 
    {
        LoginDTO dto = new LoginDTO();
        dto.setUsername("testuser");
        dto.setPassword("wrong");

        when(userService.login(any())).thenThrow(new ParamException("用户名或密码错误"));

        mockMvc.perform(post("/api/v1/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("用户名或密码错误"));
    }

    @Test
    @DisplayName("登录用户不存在返回 404")
    void login_用户不存在_返回404() throws Exception 
    {
        LoginDTO dto = new LoginDTO();
        dto.setUsername("nonexistent");
        dto.setPassword("123456");

        when(userService.login(any())).thenThrow(new NotFoundException("用户不存在"));

        mockMvc.perform(post("/api/v1/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("用户不存在"));
    }

    @Test
    @DisplayName("登录账号被禁用返回 403")
    void login_账号被禁用_返回403() throws Exception 
    {
        LoginDTO dto = new LoginDTO();
        dto.setUsername("disabled");
        dto.setPassword("123456");

        when(userService.login(any())).thenThrow(new ForbiddenException("账号已被禁用"));

        mockMvc.perform(post("/api/v1/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("账号已被禁用"));
    }

    // ==================== 个人信息 ====================

    @Test
    @DisplayName("已登录用户查询个人信息返回 200")
    void getMe_已登录_返回200() throws Exception 
    {
        User user = new User();
        user.setId(1L);
        user.setUsername("testuser");
        user.setName("测试用户");
        user.setPhone("13800138000");
        user.setStatus(1);

        when(userService.getCurrentUser(anyLong())).thenReturn(Result.success(user));

        mockMvc.perform(get("/api/v1/users/me")
                        .sessionAttr("loginUser", new LoginUser(1L, UserRole.USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.username").value("testuser"));
    }

    @Test
    @DisplayName("未登录查询个人信息返回 401")
    void getMe_未登录_返回401() throws Exception 
    {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("修改个人信息成功返回 200")
    void updateMe_修改个人信息成功_返回200() throws Exception 
    {
        UpdateUserDTO dto = new UpdateUserDTO();
        dto.setName("新昵称");

        when(userService.updateCurrentUser(any(), anyLong())).thenReturn(Result.success("修改成功"));

        mockMvc.perform(patch("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .sessionAttr("loginUser", new LoginUser(1L, UserRole.USER))
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("修改成功"));
    }
}