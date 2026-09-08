package elm.service;

import elm.common.LoginUser;
import elm.common.Result;
import elm.common.ResultCode;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.AuthLoginDTO;
import elm.entity.User;
import elm.mapper.UserMapper;
import elm.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthService 测试")
class AuthServiceTest {

    @Mock
    private UserMapper userMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AuthServiceImpl authService;

    private final BCryptPasswordEncoder realEncoder = new BCryptPasswordEncoder();

    @BeforeEach
    void setUp() {
        lenient().when(passwordEncoder.matches(anyString(), anyString())).thenAnswer(invocation -> {
            String raw = invocation.getArgument(0);
            String encoded = invocation.getArgument(1);
            return realEncoder.matches(raw, encoded);
        });
    }

    @Test
    @DisplayName("顾客登录成功")
    void login_customerSuccess() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("123456");

        User mockUser = new User();
        mockUser.setId(1L);
        mockUser.setPhone("13800138000");
        mockUser.setPassword(realEncoder.encode("123456"));
        mockUser.setStatus(1);

        when(userMapper.selectOne(any())).thenReturn(mockUser);

        Result<Object> result = authService.login(dto);

        assertEquals(ResultCode.SUCCESS, result.getCode());
        assertEquals("登录成功", result.getMsg());
        assertNotNull(result.getData());
        assertTrue(result.getData() instanceof LoginUser);
        LoginUser loginUser = (LoginUser) result.getData();
        assertEquals(1L, loginUser.getId());
        assertEquals(UserRole.CUSTOMER, loginUser.getRole());
    }

    @Test
    @DisplayName("登录角色为空抛出 ParamException")
    void login_roleEmpty() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("");
        dto.setAccount("13800138000");
        dto.setPassword("123456");

        assertThrows(ParamException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("登录角色不支持抛出 ParamException")
    void login_roleUnsupported() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("ADMIN");
        dto.setAccount("13800138000");
        dto.setPassword("123456");

        assertThrows(ParamException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("商家登录暂未实现抛出 ParamException")
    void login_merchantNotImplemented() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("MERCHANT");
        dto.setAccount("13900139000");
        dto.setPassword("123456");

        assertThrows(ParamException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("账号为空抛出 ParamException")
    void login_accountEmpty() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("");
        dto.setPassword("123456");

        assertThrows(ParamException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("密码为空抛出 ParamException")
    void login_passwordEmpty() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("");

        assertThrows(ParamException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("用户不存在抛出 NotFoundException")
    void login_userNotFound() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13900139000");
        dto.setPassword("123456");

        when(userMapper.selectOne(any())).thenReturn(null);

        assertThrows(NotFoundException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("密码错误抛出 ParamException")
    void login_wrongPassword() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("wrong");

        User mockUser = new User();
        mockUser.setId(1L);
        mockUser.setPhone("13800138000");
        mockUser.setPassword(realEncoder.encode("123456"));
        mockUser.setStatus(1);

        when(userMapper.selectOne(any())).thenReturn(mockUser);

        assertThrows(ParamException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("账号被禁用抛出 ForbiddenException")
    void login_accountDisabled() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("CUSTOMER");
        dto.setAccount("13800138000");
        dto.setPassword("123456");

        User mockUser = new User();
        mockUser.setId(1L);
        mockUser.setPhone("13800138000");
        mockUser.setPassword(realEncoder.encode("123456"));
        mockUser.setStatus(0);

        when(userMapper.selectOne(any())).thenReturn(mockUser);

        assertThrows(ForbiddenException.class, () -> authService.login(dto));
    }
}