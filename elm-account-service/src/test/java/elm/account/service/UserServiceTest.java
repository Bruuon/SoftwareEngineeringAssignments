package elm.account.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

import elm.account.dto.RegisterDTO;
import elm.account.dto.UpdateUserDTO;
import elm.account.dto.UserResponseDTO;
import elm.account.entity.User;
import elm.account.mapper.UserMapper;
import elm.account.service.impl.UserServiceImpl;
import elm.common.exception.DuplicateException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserService 层测试")
public class UserServiceTest {

    @Mock private UserMapper userMapper;

    @Mock private PasswordEncoder passwordEncoder;

    @Mock private elm.account.mapper.RegistrationOutboxMapper outbox;

    @InjectMocks private UserServiceImpl userService;

    // ==================== 注册 ====================

    @Test
    @DisplayName("注册成功返回成功结果")
    void register_成功_返回成功结果() {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("13800138000");
        dto.setPassword("123456");
        dto.setNickname("测试用户");

        when(userMapper.selectOne(any())).thenReturn(null);
        when(userMapper.insert(any())).thenReturn(1);
        when(passwordEncoder.encode(anyString())).thenReturn("encrypted");

        userService.register(dto);

        verify(userMapper, times(1)).insert(any());
    }

    @Test
    @DisplayName("用户插入成功后记录同一用户的待发注册消息")
    void register_recordsMessageForDelivery() {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("13800138000");
        dto.setPassword("123456");
        dto.setNickname("测试用户");
        when(userMapper.selectOne(any())).thenReturn(null);
        when(userMapper.insert(any()))
                .thenAnswer(
                        invocation -> {
                            User saved = invocation.getArgument(0);
                            saved.setId(42L);
                            return 1;
                        });
        when(passwordEncoder.encode(anyString())).thenReturn("encrypted");

        userService.register(dto);

        verify(outbox).enqueue(42L);
    }

    @Test
    @DisplayName("注册手机号已存在抛出 DuplicateException")
    void register_手机号已存在_抛出DuplicateException() {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("13800138000");
        dto.setPassword("123456");
        dto.setNickname("测试用户");

        User existUser = new User();
        existUser.setPhone("13800138000");
        when(userMapper.selectOne(any())).thenReturn(existUser);

        assertThrows(DuplicateException.class, () -> userService.register(dto));
        verify(userMapper, never()).insert(any());
    }

    @Test
    @DisplayName("注册密码长度不足抛出 ParamException")
    void register_密码长度不足_抛出ParamException() {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("13800138000");
        dto.setPassword("12345");

        assertThrows(ParamException.class, () -> userService.register(dto));
        verify(userMapper, never()).insert(any());
        verify(userMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("注册密码超长抛出 ParamException")
    void register_密码超长_抛出ParamException() {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("13800138000");
        dto.setPassword("123456789012345678901");

        assertThrows(ParamException.class, () -> userService.register(dto));
        verify(userMapper, never()).insert(any());
        verify(userMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("注册手机号为空抛出 ParamException")
    void register_手机号为空_抛出ParamException() {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("");
        dto.setPassword("123456");
        dto.setNickname("测试用户");
        assertThrows(ParamException.class, () -> userService.register(dto));
        verify(userMapper, never()).insert(any());
        verify(userMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("注册昵称为空抛出 ParamException")
    void register_昵称为空_抛出ParamException() {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("13800138000");
        dto.setPassword("123456");
        dto.setNickname("   ");
        assertThrows(ParamException.class, () -> userService.register(dto));
        verify(userMapper, never()).insert(any());
        verify(userMapper, never()).selectOne(any());
    }

    // ==================== 个人信息 ====================

    @Test
    @DisplayName("查询个人信息成功返回 UserResponseDTO")
    void getCurrentUser_成功_返回User() {
        Long userId = 1L;

        User mockUser = new User();
        mockUser.setId(1L);
        mockUser.setPhone("13800138000");
        mockUser.setNickname("测试用户");
        mockUser.setPassword("encrypted");
        mockUser.setStatus(1);

        when(userMapper.selectById(userId)).thenReturn(mockUser);

        UserResponseDTO result = userService.getCurrentUser(userId);

        assertNotNull(result);
        assertEquals("测试用户", result.getNickname());
        verify(userMapper, times(1)).selectById(userId);
    }

    @Test
    @DisplayName("查询个人信息用户不存在抛出 NotFoundException")
    void getCurrentUser_用户不存在_抛出NotFoundException() {
        Long userId = 999L;

        when(userMapper.selectById(userId)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> userService.getCurrentUser(userId));
        verify(userMapper, times(1)).selectById(userId);
    }

    // ==================== 修改个人信息 ====================

    @Test
    @DisplayName("修改个人信息成功返回成功结果")
    void updateCurrentUser_成功_返回成功结果() {
        Long userId = 1L;
        UpdateUserDTO dto = new UpdateUserDTO();
        dto.setNickname("新昵称");
        dto.setGender(1);

        User mockUser = new User();
        mockUser.setId(1L);
        mockUser.setPhone("13800138000");
        mockUser.setNickname("测试用户");
        mockUser.setStatus(1);

        when(userMapper.selectById(userId)).thenReturn(mockUser);
        when(userMapper.updateById(any())).thenReturn(1);

        userService.updateCurrentUser(dto, userId);

        verify(userMapper, times(1)).selectById(userId);
        verify(userMapper, times(1)).updateById(any());
    }

    @Test
    @DisplayName("修改个人信息用户不存在抛出 NotFoundException")
    void updateCurrentUser_用户不存在_抛出NotFoundException() {
        Long userId = 999L;
        UpdateUserDTO dto = new UpdateUserDTO();
        dto.setNickname("新昵称");

        when(userMapper.selectById(userId)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> userService.updateCurrentUser(dto, userId));
        verify(userMapper, times(1)).selectById(userId);
        verify(userMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改个人信息传入空昵称不更新昵称")
    void updateCurrentUser_空昵称_不更新昵称() {
        Long userId = 1L;
        UpdateUserDTO dto = new UpdateUserDTO();
        dto.setNickname("   ");

        User mockUser = new User();
        mockUser.setId(1L);
        mockUser.setPhone("13800138000");
        mockUser.setNickname("测试用户");
        mockUser.setStatus(1);

        when(userMapper.selectById(userId)).thenReturn(mockUser);
        when(userMapper.updateById(any())).thenReturn(1);

        userService.updateCurrentUser(dto, userId);

        verify(userMapper).updateById(argThat(user -> user.getNickname().equals("测试用户")));
    }

    @Test
    @DisplayName("注册手机号格式不正确抛出 ParamException")
    void register_手机号格式不正确_抛出ParamException() {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("abc");
        dto.setPassword("123456");
        dto.setNickname("测试用户");

        assertThrows(ParamException.class, () -> userService.register(dto));
        verify(userMapper, never()).insert(any());
        verify(userMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("注册手机号第二位为 2 抛出 ParamException")
    void register_手机号第二位为2_抛出ParamException() {
        RegisterDTO dto = new RegisterDTO();
        dto.setPhone("12345678901");
        dto.setPassword("123456");
        dto.setNickname("测试用户");

        assertThrows(ParamException.class, () -> userService.register(dto));
        verify(userMapper, never()).insert(any());
        verify(userMapper, never()).selectOne(any());
    }
}
