package elm.service;

import elm.common.LoginUser;
import elm.common.Result;
import elm.common.ResultCode;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.AuthLoginDTO;
import elm.entity.Admin;
import elm.entity.Merchant;
import elm.entity.User;
import elm.mapper.AdminMapper;
import elm.mapper.MerchantMapper;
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
    private MerchantMapper merchantMapper;

    @Mock
    private AdminMapper adminMapper;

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

    // ==================== 顾客登录 ====================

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
    @DisplayName("顾客密码错误抛出 ParamException")
    void login_customerWrongPassword() {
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
    @DisplayName("顾客账号被禁用抛出 ForbiddenException")
    void login_customerDisabled() {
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

    // ==================== 商家登录 ====================

    @Test
    @DisplayName("商家登录成功")
    void login_merchantSuccess() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("MERCHANT");
        dto.setAccount("13900139000");
        dto.setPassword("123456");

        Merchant mockMerchant = new Merchant();
        mockMerchant.setId(1L);
        mockMerchant.setPhone("13900139000");
        mockMerchant.setPassword(realEncoder.encode("123456"));
        mockMerchant.setAuditStatus(1);
        mockMerchant.setAccountStatus(1);

        when(merchantMapper.selectOne(any())).thenReturn(mockMerchant);

        Result<Object> result = authService.login(dto);

        assertEquals(ResultCode.SUCCESS, result.getCode());
        assertEquals("登录成功", result.getMsg());
        assertNotNull(result.getData());
        assertTrue(result.getData() instanceof LoginUser);
        LoginUser loginUser = (LoginUser) result.getData();
        assertEquals(1L, loginUser.getId());
        assertEquals(UserRole.MERCHANT, loginUser.getRole());
    }

    @Test
    @DisplayName("商家不存在抛出 NotFoundException")
    void login_merchantNotFound() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("MERCHANT");
        dto.setAccount("13900139000");
        dto.setPassword("123456");

        when(merchantMapper.selectOne(any())).thenReturn(null);

        assertThrows(NotFoundException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("商家密码错误抛出 ParamException")
    void login_merchantWrongPassword() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("MERCHANT");
        dto.setAccount("13900139000");
        dto.setPassword("wrong");

        Merchant mockMerchant = new Merchant();
        mockMerchant.setId(1L);
        mockMerchant.setPhone("13900139000");
        mockMerchant.setPassword(realEncoder.encode("123456"));
        mockMerchant.setAuditStatus(1);
        mockMerchant.setAccountStatus(1);

        when(merchantMapper.selectOne(any())).thenReturn(mockMerchant);

        assertThrows(ParamException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("商家账号待审核抛出 ForbiddenException")
    void login_merchantPending() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("MERCHANT");
        dto.setAccount("13900139000");
        dto.setPassword("123456");

        Merchant mockMerchant = new Merchant();
        mockMerchant.setId(1L);
        mockMerchant.setPhone("13900139000");
        mockMerchant.setPassword(realEncoder.encode("123456"));
        mockMerchant.setAuditStatus(0);
        mockMerchant.setAccountStatus(0);

        when(merchantMapper.selectOne(any())).thenReturn(mockMerchant);

        assertThrows(ForbiddenException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("商家申请被拒绝抛出 ForbiddenException")
    void login_merchantRejected() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("MERCHANT");
        dto.setAccount("13900139000");
        dto.setPassword("123456");

        Merchant mockMerchant = new Merchant();
        mockMerchant.setId(1L);
        mockMerchant.setPhone("13900139000");
        mockMerchant.setPassword(realEncoder.encode("123456"));
        mockMerchant.setAuditStatus(2);
        mockMerchant.setAccountStatus(0);

        when(merchantMapper.selectOne(any())).thenReturn(mockMerchant);

        assertThrows(ForbiddenException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("商家账号被禁用抛出 ForbiddenException")
    void login_merchantDisabled() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("MERCHANT");
        dto.setAccount("13900139000");
        dto.setPassword("123456");

        Merchant mockMerchant = new Merchant();
        mockMerchant.setId(1L);
        mockMerchant.setPhone("13900139000");
        mockMerchant.setPassword(realEncoder.encode("123456"));
        mockMerchant.setAuditStatus(1);
        mockMerchant.setAccountStatus(0);

        when(merchantMapper.selectOne(any())).thenReturn(mockMerchant);

        assertThrows(ForbiddenException.class, () -> authService.login(dto));
    }

    // ==================== 管理员登录 ====================

    @Test
    @DisplayName("管理员登录成功")
    void login_adminSuccess() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("ADMIN");
        dto.setAccount("demo_admin");
        dto.setPassword("123456");

        Admin mockAdmin = new Admin();
        mockAdmin.setId(900001L);
        mockAdmin.setAccount("demo_admin");
        mockAdmin.setPassword(realEncoder.encode("123456"));
        mockAdmin.setStatus(1);

        when(adminMapper.selectOne(any())).thenReturn(mockAdmin);

        Result<Object> result = authService.login(dto);

        assertEquals(ResultCode.SUCCESS, result.getCode());
        assertEquals("登录成功", result.getMsg());
        assertNotNull(result.getData());
        assertTrue(result.getData() instanceof LoginUser);
        LoginUser loginUser = (LoginUser) result.getData();
        assertEquals(900001L, loginUser.getId());
        assertEquals(UserRole.ADMIN, loginUser.getRole());
    }

    @Test
    @DisplayName("管理员不存在抛出 NotFoundException")
    void login_adminNotFound() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("ADMIN");
        dto.setAccount("nobody");
        dto.setPassword("123456");

        when(adminMapper.selectOne(any())).thenReturn(null);

        assertThrows(NotFoundException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("管理员密码错误抛出 ParamException")
    void login_adminWrongPassword() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("ADMIN");
        dto.setAccount("demo_admin");
        dto.setPassword("wrong");

        Admin mockAdmin = new Admin();
        mockAdmin.setId(900001L);
        mockAdmin.setAccount("demo_admin");
        mockAdmin.setPassword(realEncoder.encode("123456"));
        mockAdmin.setStatus(1);

        when(adminMapper.selectOne(any())).thenReturn(mockAdmin);

        assertThrows(ParamException.class, () -> authService.login(dto));
    }

    @Test
    @DisplayName("管理员账号被禁用抛出 ForbiddenException")
    void login_adminDisabled() {
        AuthLoginDTO dto = new AuthLoginDTO();
        dto.setRole("ADMIN");
        dto.setAccount("demo_admin");
        dto.setPassword("123456");

        Admin mockAdmin = new Admin();
        mockAdmin.setId(900001L);
        mockAdmin.setAccount("demo_admin");
        mockAdmin.setPassword(realEncoder.encode("123456"));
        mockAdmin.setStatus(0);

        when(adminMapper.selectOne(any())).thenReturn(mockAdmin);

        assertThrows(ForbiddenException.class, () -> authService.login(dto));
    }

    // ==================== 通用参数校验 ====================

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
        dto.setRole("UNKNOWN");
        dto.setAccount("13800138000");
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
}