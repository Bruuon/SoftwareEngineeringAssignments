package elm.account.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import elm.account.domain.RegistrationOutcome;
import elm.account.dto.MerchantRegisterDTO;
import elm.account.dto.MerchantResponseDTO;
import elm.account.entity.Merchant;
import elm.account.mapper.MerchantMapper;
import elm.account.service.impl.MerchantServiceImpl;
import elm.common.exception.DuplicateException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@ExtendWith(MockitoExtension.class)
@DisplayName("商家 Service 测试")
public class MerchantServiceTest {

    @Mock private MerchantMapper merchantMapper;

    @Mock private PasswordEncoder passwordEncoder;

    @Mock private java.time.Clock clock;

    @org.junit.jupiter.api.BeforeEach
    void configureClock() {
        org.mockito.Mockito.lenient().when(clock.instant()).thenReturn(java.time.Instant.EPOCH);
        org.mockito.Mockito.lenient().when(clock.getZone()).thenReturn(java.time.ZoneOffset.UTC);
    }

    @InjectMocks private MerchantServiceImpl merchantService;

    private final BCryptPasswordEncoder realEncoder = new BCryptPasswordEncoder();

    @BeforeAll
    static void initMybatisPlusMeta() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new Configuration(), ""), Merchant.class);
    }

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

        RegistrationOutcome result = merchantService.register(dto);

        assertEquals("注册成功，等待管理员审核", result.getMessage());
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
        existMerchant.setAuditStatus(1);

        when(merchantMapper.selectOne(any())).thenReturn(existMerchant);

        assertThrows(DuplicateException.class, () -> merchantService.register(dto));
        verify(merchantMapper, never()).insert(any());
        verify(merchantMapper, never()).updateById(any());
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

    // ==================== 被拒后重新提交 ====================

    @Test
    @DisplayName("手机号待审核时拒绝重复提交")
    void register_待审核_抛出DuplicateException() {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");
        dto.setContactName("张三");

        Merchant exist = new Merchant();
        exist.setPhone("13900139000");
        exist.setAuditStatus(0);

        when(merchantMapper.selectOne(any())).thenReturn(exist);

        assertThrows(DuplicateException.class, () -> merchantService.register(dto));
        verify(merchantMapper, never()).insert(any());
        verify(merchantMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("手机号被拒绝时允许重新提交")
    void register_被拒绝_允许重新提交() {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("newpass123");
        dto.setMerchantName("新商家名");
        dto.setPhone("13900139000");
        dto.setContactName("李四");

        Merchant exist = new Merchant();
        exist.setId(1L);
        exist.setPhone("13900139000");
        exist.setAuditStatus(2);
        exist.setAccountStatus(0);
        exist.setRejectReason("资料不全");

        when(merchantMapper.selectOne(any())).thenReturn(exist);
        when(passwordEncoder.encode(any())).thenReturn(realEncoder.encode("newpass123"));
        when(merchantMapper.updateById(any())).thenReturn(1);

        RegistrationOutcome result = merchantService.register(dto);

        assertEquals("重新提交成功，等待管理员审核", result.getMessage());

        ArgumentCaptor<Merchant> captor = ArgumentCaptor.forClass(Merchant.class);
        verify(merchantMapper).updateById(captor.capture());

        Merchant updated = captor.getValue();
        assertEquals(Integer.valueOf(0), updated.getAuditStatus());
        assertEquals(Integer.valueOf(0), updated.getAccountStatus());
        assertNull(updated.getRejectReason());
        assertEquals("新商家名", updated.getMerchantName());
        assertEquals("李四", updated.getContactName());

        verify(merchantMapper, never()).insert(any());
    }

    // ==================== 查询全部商家 ====================

    @Test
    @DisplayName("查询全部商家返回列表")
    void listAll_returnsMerchants() {
        Merchant m1 = new Merchant();
        m1.setId(1L);
        m1.setPhone("13900000001");
        m1.setMerchantName("商家A");
        m1.setContactName("张三");
        m1.setAuditStatus(1);
        m1.setAccountStatus(1);

        Merchant m2 = new Merchant();
        m2.setId(2L);
        m2.setPhone("13900000002");
        m2.setMerchantName("商家B");
        m2.setContactName("李四");
        m2.setAuditStatus(0);
        m2.setAccountStatus(0);

        when(merchantMapper.selectList(any())).thenReturn(Arrays.asList(m1, m2));

        List<MerchantResponseDTO> result = merchantService.listAll();

        assertNotNull(result);
        assertEquals(2, result.size());
        assertEquals("商家A", result.get(0).getMerchantName());
        assertEquals("商家B", result.get(1).getMerchantName());
        verify(merchantMapper, times(1)).selectList(any());
    }

    @Test
    @DisplayName("查询全部商家：无数据返回空列表")
    void listAll_emptyList() {
        when(merchantMapper.selectList(any())).thenReturn(Collections.emptyList());

        List<MerchantResponseDTO> result = merchantService.listAll();

        assertNotNull(result);
        assertEquals(0, result.size());
    }

    // ==================== 账号治理 ====================

    @Test
    @DisplayName("停用商家账号成功")
    void disableMerchant_success() {
        Merchant merchant = new Merchant();
        merchant.setId(1L);
        merchant.setAuditStatus(1);
        merchant.setAccountStatus(1);

        when(merchantMapper.selectById(1L)).thenReturn(merchant);
        when(merchantMapper.updateById(any())).thenReturn(1);

        merchantService.disableMerchant(1L);

        verify(merchantMapper).updateById(argThat(m -> m.getAccountStatus() == 0));
    }

    @Test
    @DisplayName("停用商家：商家不存在抛 NotFoundException")
    void disableMerchant_notFound() {
        when(merchantMapper.selectById(1L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> merchantService.disableMerchant(1L));
        verify(merchantMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("停用商家：未通过审核抛 ParamException")
    void disableMerchant_notApproved() {
        Merchant merchant = new Merchant();
        merchant.setId(1L);
        merchant.setAuditStatus(0);
        merchant.setAccountStatus(0);

        when(merchantMapper.selectById(1L)).thenReturn(merchant);

        assertThrows(ParamException.class, () -> merchantService.disableMerchant(1L));
        verify(merchantMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("停用商家：已停用的商家抛 ParamException")
    void disableMerchant_alreadyDisabled() {
        Merchant merchant = new Merchant();
        merchant.setId(1L);
        merchant.setAuditStatus(1);
        merchant.setAccountStatus(0);

        when(merchantMapper.selectById(1L)).thenReturn(merchant);

        assertThrows(ParamException.class, () -> merchantService.disableMerchant(1L));
        verify(merchantMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("启用商家账号成功")
    void enableMerchant_success() {
        Merchant merchant = new Merchant();
        merchant.setId(1L);
        merchant.setAuditStatus(1);
        merchant.setAccountStatus(0);

        when(merchantMapper.selectById(1L)).thenReturn(merchant);
        when(merchantMapper.updateById(any())).thenReturn(1);

        merchantService.enableMerchant(1L);

        verify(merchantMapper).updateById(argThat(m -> m.getAccountStatus() == 1));
    }

    @Test
    @DisplayName("启用商家：已启用的商家抛 ParamException")
    void enableMerchant_alreadyEnabled() {
        Merchant merchant = new Merchant();
        merchant.setId(1L);
        merchant.setAuditStatus(1);
        merchant.setAccountStatus(1);

        when(merchantMapper.selectById(1L)).thenReturn(merchant);

        assertThrows(ParamException.class, () -> merchantService.enableMerchant(1L));
        verify(merchantMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("商家注册手机号格式不正确抛 ParamException")
    void register_invalidPhoneFormat_throwsParamException() {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("abc");
        dto.setContactName("张三");

        assertThrows(ParamException.class, () -> merchantService.register(dto));
        verify(merchantMapper, never()).insert(any());
        verify(merchantMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("商家注册手机号以 0 开头抛 ParamException")
    void register_phoneStartsWithZero_throwsParamException() {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("01234567890");
        dto.setContactName("张三");

        assertThrows(ParamException.class, () -> merchantService.register(dto));
        verify(merchantMapper, never()).insert(any());
    }

    // ==================== 审核 ====================

    @Test
    @DisplayName("审核通过：置为已通过并启用账号，清空拒绝原因")
    void auditMerchant_approvesAndEnablesAccount() {
        Merchant merchant = new Merchant();
        merchant.setId(1L);
        merchant.setAuditStatus(0);
        merchant.setAccountStatus(0);
        merchant.setRejectReason("上次被拒的原因");

        when(merchantMapper.selectById(1L)).thenReturn(merchant);
        when(merchantMapper.updateById(any())).thenReturn(1);

        merchantService.auditMerchant(1L, 1, null);

        verify(merchantMapper)
                .updateById(
                        argThat(
                                m ->
                                        m.getAuditStatus() == 1
                                                && m.getAccountStatus() == 1
                                                && m.getRejectReason() == null
                                                && m.getReviewedAt() != null));
    }

    @Test
    @DisplayName("审核拒绝：置为已拒绝并记录拒绝原因，账号保持禁用")
    void auditMerchant_rejectsAndKeepsReason() {
        Merchant merchant = new Merchant();
        merchant.setId(1L);
        merchant.setAuditStatus(0);
        merchant.setAccountStatus(0);

        when(merchantMapper.selectById(1L)).thenReturn(merchant);
        when(merchantMapper.updateById(any())).thenReturn(1);

        merchantService.auditMerchant(1L, 2, "营业执照不清晰");

        verify(merchantMapper)
                .updateById(
                        argThat(
                                m ->
                                        m.getAuditStatus() == 2
                                                && m.getAccountStatus() == 0
                                                && "营业执照不清晰".equals(m.getRejectReason())));
    }

    @Test
    @DisplayName("审核：商家ID为空抛 ParamException")
    void auditMerchant_nullIdThrowsParamException() {
        assertThrows(ParamException.class, () -> merchantService.auditMerchant(null, 1, null));
        verify(merchantMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("审核：状态为空抛 ParamException")
    void auditMerchant_nullStatusThrowsParamException() {
        assertThrows(ParamException.class, () -> merchantService.auditMerchant(1L, null, null));
        verify(merchantMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("审核：状态非 1 或 2 抛 ParamException")
    void auditMerchant_invalidStatusThrowsParamException() {
        assertThrows(ParamException.class, () -> merchantService.auditMerchant(1L, 3, null));
        verify(merchantMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("审核：商家不存在抛 NotFoundException")
    void auditMerchant_notFound() {
        when(merchantMapper.selectById(1L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> merchantService.auditMerchant(1L, 1, null));
        verify(merchantMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("审核：已审核过的商家不可重复审核")
    void auditMerchant_alreadyReviewed() {
        Merchant merchant = new Merchant();
        merchant.setId(1L);
        merchant.setAuditStatus(1);

        when(merchantMapper.selectById(1L)).thenReturn(merchant);

        assertThrows(ParamException.class, () -> merchantService.auditMerchant(1L, 2, "理由"));
        verify(merchantMapper, never()).updateById(any());
    }

    // ==================== 商家信息 ====================

    @Test
    @DisplayName("查询商家信息返回不含密码的 DTO")
    void getMerchantInfo_returnsDtoWithoutPassword() {
        Merchant merchant = new Merchant();
        merchant.setId(1L);
        merchant.setPhone("13800138000");
        merchant.setPassword("encoded-secret");
        merchant.setMerchantName("测试商家");
        merchant.setContactName("张三");
        merchant.setAuditStatus(1);
        merchant.setAccountStatus(1);

        when(merchantMapper.selectById(1L)).thenReturn(merchant);

        MerchantResponseDTO dto = merchantService.getMerchantInfo(1L);

        assertEquals(1L, dto.getId());
        assertEquals("测试商家", dto.getMerchantName());
        assertEquals("13800138000", dto.getPhone());
        assertEquals(1, dto.getAuditStatus());
    }

    @Test
    @DisplayName("查询商家信息：商家不存在抛 NotFoundException")
    void getMerchantInfo_notFound() {
        when(merchantMapper.selectById(9L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> merchantService.getMerchantInfo(9L));
    }

    // ==================== 账号治理补充分支 ====================

    @Test
    @DisplayName("停用商家：商家ID为空抛 ParamException")
    void disableMerchant_nullIdThrowsParamException() {
        assertThrows(ParamException.class, () -> merchantService.disableMerchant(null));
        verify(merchantMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("启用商家：商家ID为空抛 ParamException")
    void enableMerchant_nullIdThrowsParamException() {
        assertThrows(ParamException.class, () -> merchantService.enableMerchant(null));
        verify(merchantMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("启用商家：商家不存在抛 NotFoundException")
    void enableMerchant_notFound() {
        when(merchantMapper.selectById(1L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> merchantService.enableMerchant(1L));
        verify(merchantMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("启用商家：未通过审核抛 ParamException")
    void enableMerchant_notApproved() {
        Merchant merchant = new Merchant();
        merchant.setId(1L);
        merchant.setAuditStatus(2);
        merchant.setAccountStatus(0);

        when(merchantMapper.selectById(1L)).thenReturn(merchant);

        assertThrows(ParamException.class, () -> merchantService.enableMerchant(1L));
        verify(merchantMapper, never()).updateById(any());
    }
}
