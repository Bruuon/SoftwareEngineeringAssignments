package elm.service;

import elm.common.Result;
import elm.common.ResultCode;
import elm.common.exception.DuplicateException;
import elm.common.exception.ParamException;
import elm.dto.MerchantRegisterDTO;
import elm.entity.Merchant;
import elm.mapper.MerchantMapper;
import elm.service.impl.MerchantServiceImpl;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("商家 Service 测试")
public class MerchantServiceTest {

    @Mock
    private MerchantMapper merchantMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private MerchantServiceImpl merchantService;

    private final BCryptPasswordEncoder realEncoder = new BCryptPasswordEncoder();

    // ==================== 注册 ====================

    @Test
    @DisplayName("商家注册成功返回成功结果")
    void register_成功_返回成功结果() {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");
        dto.setContactName("张三");

        when(merchantMapper.selectOne(any())).thenReturn(null);
        when(passwordEncoder.encode(any())).thenReturn(realEncoder.encode("123456"));
        when(merchantMapper.insert(any())).thenReturn(1);

        Result<Object> result = merchantService.register(dto);

        assertEquals(ResultCode.SUCCESS, result.getCode());
        assertEquals("注册成功，等待管理员审核", result.getMsg());
        verify(merchantMapper, times(1)).insert(any());
    }

    @Test
    @DisplayName("商家注册手机号已存在抛出 DuplicateException")
    void register_手机号已存在_抛出DuplicateException() {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");
        dto.setContactName("张三");

        Merchant existMerchant = new Merchant();
        existMerchant.setPhone("13900139000");

        when(merchantMapper.selectOne(any())).thenReturn(existMerchant);

        assertThrows(DuplicateException.class, () -> merchantService.register(dto));
        verify(merchantMapper, never()).insert(any());
    }

    @Test
    @DisplayName("商家注册手机号为空抛出 ParamException")
    void register_手机号为空_抛出ParamException() {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("");
        dto.setContactName("张三");

        assertThrows(ParamException.class, () -> merchantService.register(dto));
        verify(merchantMapper, never()).insert(any());
        verify(merchantMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("商家注册密码长度不足抛出 ParamException")
    void register_密码长度不足_抛出ParamException() {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("12345");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");
        dto.setContactName("张三");

        assertThrows(ParamException.class, () -> merchantService.register(dto));
        verify(merchantMapper, never()).insert(any());
        verify(merchantMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("商家注册商家名称为空抛出 ParamException")
    void register_商家名称为空_抛出ParamException() {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("123456");
        dto.setMerchantName("");
        dto.setPhone("13900139000");
        dto.setContactName("张三");

        assertThrows(ParamException.class, () -> merchantService.register(dto));
        verify(merchantMapper, never()).insert(any());
        verify(merchantMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("商家注册联系人姓名为空抛出 ParamException")
    void register_联系人姓名为空_抛出ParamException() {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");
        dto.setContactName("");

        assertThrows(ParamException.class, () -> merchantService.register(dto));
        verify(merchantMapper, never()).insert(any());
        verify(merchantMapper, never()).selectOne(any());
    }
}