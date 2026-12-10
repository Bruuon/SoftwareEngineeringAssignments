package elm.shop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.common.PageResult;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.shop.dto.ShopAuditListItemDTO;
import elm.shop.entity.Shop;
import elm.shop.entity.ShopAudit;
import elm.shop.mapper.ShopAuditMapper;
import elm.shop.mapper.ShopMapper;
import elm.shop.service.impl.ShopAuditServiceImpl;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;

@ExtendWith(MockitoExtension.class)
class ShopAuditServiceTest {

    @BeforeAll
    static void initializeMyBatisPlusMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");

        TableInfoHelper.initTableInfo(assistant, ShopAudit.class);
        TableInfoHelper.initTableInfo(assistant, Shop.class);
    }

    @Mock private ShopAuditMapper shopAuditMapper;

    @Mock private ShopMapper shopMapper;

    @InjectMocks private ShopAuditServiceImpl shopAuditService;

    // ==================== 审核 ====================

    @Test
    @DisplayName("审核通过：把新数据同步到 shops 表，auditStatus 设为 1")
    void audit_approve_syncsNewDataToShop() {
        ShopAudit audit = new ShopAudit();
        audit.setId(1L);
        audit.setShopId(10L);
        audit.setMerchantId(1L);
        audit.setNewShopName("新店名");
        audit.setNewAddress("新地址");
        audit.setNewLongitude(new BigDecimal("116.420000"));
        audit.setNewLatitude(new BigDecimal("39.910000"));
        audit.setNewPhone("13900139000");
        audit.setStatus(0);

        Shop shop = new Shop();
        shop.setId(10L);
        shop.setShopName("旧店名");
        shop.setAddress("旧地址");
        shop.setPhone("13800138000");
        shop.setAuditStatus(1);

        when(shopAuditMapper.lockById(1L)).thenReturn(audit);
        when(shopMapper.lockById(10L)).thenReturn(shop);
        when(shopAuditMapper.updateById(any(ShopAudit.class))).thenReturn(1);
        when(shopMapper.updateById(any(Shop.class))).thenReturn(1);

        shopAuditService.audit(1L, 1, "符合要求");

        ArgumentCaptor<ShopAudit> auditCaptor = ArgumentCaptor.forClass(ShopAudit.class);
        verify(shopAuditMapper).updateById(auditCaptor.capture());
        assertEquals(Integer.valueOf(1), auditCaptor.getValue().getStatus());

        ArgumentCaptor<Shop> shopCaptor = ArgumentCaptor.forClass(Shop.class);
        verify(shopMapper).updateById(shopCaptor.capture());
        assertEquals("新店名", shopCaptor.getValue().getShopName());
        assertEquals("新地址", shopCaptor.getValue().getAddress());
        assertEquals(audit.getNewLongitude(), shopCaptor.getValue().getLongitude());
        assertEquals(audit.getNewLatitude(), shopCaptor.getValue().getLatitude());
        assertEquals("13900139000", shopCaptor.getValue().getPhone());
        assertEquals(Integer.valueOf(1), shopCaptor.getValue().getAuditStatus());
        assertNull(shopCaptor.getValue().getRejectReason());
    }

    @Test
    @DisplayName("审核通过：店铺原为已拒绝，通过后 auditStatus 变为 1")
    void audit_approve_whenShopWasRejected_setsAuditStatusTo1() {
        ShopAudit audit = new ShopAudit();
        audit.setId(1L);
        audit.setShopId(10L);
        audit.setNewShopName("新店名");
        audit.setStatus(0);

        Shop shop = new Shop();
        shop.setId(10L);
        shop.setShopName("旧店名");
        shop.setAuditStatus(2);
        shop.setRejectReason("之前不符合要求");

        when(shopAuditMapper.lockById(1L)).thenReturn(audit);
        when(shopAuditMapper.updateById(any())).thenReturn(1);
        when(shopMapper.lockById(10L)).thenReturn(shop);
        when(shopMapper.updateById(any(Shop.class))).thenReturn(1);

        shopAuditService.audit(1L, 1, "符合要求");

        ArgumentCaptor<Shop> captor = ArgumentCaptor.forClass(Shop.class);
        verify(shopMapper).updateById(captor.capture());
        assertEquals(Integer.valueOf(1), captor.getValue().getAuditStatus());
        assertNull(captor.getValue().getRejectReason());
    }

    @Test
    @DisplayName("审核通过：店铺原为待审核，通过后 auditStatus 变为 1")
    void audit_approve_whenShopWasPending_setsAuditStatusTo1() {
        ShopAudit audit = new ShopAudit();
        audit.setId(1L);
        audit.setShopId(10L);
        audit.setNewShopName("新店名");
        audit.setStatus(0);

        Shop shop = new Shop();
        shop.setId(10L);
        shop.setAuditStatus(0);

        when(shopAuditMapper.lockById(1L)).thenReturn(audit);
        when(shopAuditMapper.updateById(any())).thenReturn(1);
        when(shopMapper.lockById(10L)).thenReturn(shop);
        when(shopMapper.updateById(any(Shop.class))).thenReturn(1);

        shopAuditService.audit(1L, 1, "符合要求");

        ArgumentCaptor<Shop> captor = ArgumentCaptor.forClass(Shop.class);
        verify(shopMapper).updateById(captor.capture());
        assertEquals(Integer.valueOf(1), captor.getValue().getAuditStatus());
    }

    @Test
    @DisplayName("审核拒绝：店铺原为已通过，不修改 shops 表")
    void audit_reject_doesNotUpdateShop() {
        ShopAudit audit = new ShopAudit();
        audit.setId(1L);
        audit.setShopId(10L);
        audit.setNewShopName("新店名");
        audit.setNewLongitude(new BigDecimal("116.420000"));
        audit.setNewLatitude(new BigDecimal("39.910000"));
        audit.setStatus(0);

        Shop shop = new Shop();
        shop.setId(10L);
        shop.setAuditStatus(1);
        shop.setLongitude(new BigDecimal("116.400000"));
        shop.setLatitude(new BigDecimal("39.900000"));

        when(shopAuditMapper.lockById(1L)).thenReturn(audit);
        when(shopAuditMapper.updateById(any(ShopAudit.class))).thenReturn(1);
        when(shopMapper.lockById(10L)).thenReturn(shop);

        shopAuditService.audit(1L, 2, "资质不符");

        ArgumentCaptor<ShopAudit> auditCaptor = ArgumentCaptor.forClass(ShopAudit.class);
        verify(shopAuditMapper).updateById(auditCaptor.capture());
        assertEquals(Integer.valueOf(2), auditCaptor.getValue().getStatus());
        assertEquals("资质不符", auditCaptor.getValue().getReason());

        verify(shopMapper, never()).updateById(any(Shop.class));
        assertEquals(new BigDecimal("116.400000"), shop.getLongitude());
        assertEquals(new BigDecimal("39.900000"), shop.getLatitude());
    }

    @Test
    @DisplayName("审核拒绝：店铺原为待审核，拒绝后 auditStatus 变为 2")
    void audit_reject_whenShopWasPending_setsAuditStatusTo2() {
        ShopAudit audit = new ShopAudit();
        audit.setId(1L);
        audit.setShopId(10L);
        audit.setStatus(0);

        Shop shop = new Shop();
        shop.setId(10L);
        shop.setAuditStatus(0);

        when(shopAuditMapper.lockById(1L)).thenReturn(audit);
        when(shopAuditMapper.updateById(any())).thenReturn(1);
        when(shopMapper.lockById(10L)).thenReturn(shop);
        when(shopMapper.updateById(any(Shop.class))).thenReturn(1);

        shopAuditService.audit(1L, 2, "不符合要求");

        ArgumentCaptor<Shop> captor = ArgumentCaptor.forClass(Shop.class);
        verify(shopMapper).updateById(captor.capture());
        assertEquals(Integer.valueOf(2), captor.getValue().getAuditStatus());
        assertEquals("不符合要求", captor.getValue().getRejectReason());
    }

    @Test
    @DisplayName("审核：auditId 为空抛 ParamException")
    void audit_nullAuditId_throwsParamException() {
        assertThrows(ParamException.class, () -> shopAuditService.audit(null, 1, "ok"));
        verify(shopAuditMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("审核：状态非法抛 ParamException")
    void audit_invalidStatus_throwsParamException() {
        assertThrows(ParamException.class, () -> shopAuditService.audit(1L, 3, "ok"));
        verify(shopAuditMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("审核：审核记录不存在抛 NotFoundException")
    void audit_notFound_throwsNotFoundException() {
        when(shopAuditMapper.lockById(1L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> shopAuditService.audit(1L, 1, "ok"));
        verify(shopAuditMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("审核：已审核的记录再次审核抛 ParamException")
    void audit_alreadyAudited_throwsParamException() {
        ShopAudit audit = new ShopAudit();
        audit.setId(1L);
        audit.setStatus(1);

        when(shopAuditMapper.lockById(1L)).thenReturn(audit);

        assertThrows(ParamException.class, () -> shopAuditService.audit(1L, 1, "ok"));
        verify(shopAuditMapper, never()).updateById(any());
    }

    // ==================== 查询列表 ====================

    @Test
    @DisplayName("查询审核列表：无数据返回空分页")
    void listAudits_returnsEmptyPage_whenNoData() {
        when(shopAuditMapper.selectPage(any(), any()))
                .thenAnswer(
                        invocation -> {
                            Page<ShopAudit> argPage = invocation.getArgument(0);
                            argPage.setRecords(Collections.emptyList());
                            argPage.setTotal(0);
                            return argPage;
                        });

        PageResult<ShopAuditListItemDTO> result = shopAuditService.listAudits(0, 1, 10);

        assertNotNull(result);
        assertEquals(0, result.getRecords().size());
        assertEquals(0L, result.getTotal());
    }

    @Test
    @DisplayName("查询审核列表：有数据返回")
    void listAudits_returnsData() {
        ShopAudit audit = new ShopAudit();
        audit.setId(1L);
        audit.setShopId(10L);
        audit.setNewShopName("新店名");
        audit.setStatus(0);

        Shop shop = new Shop();
        shop.setId(10L);
        shop.setShopName("旧店名");
        shop.setAddress("旧地址");
        shop.setPhone("13800138000");

        when(shopAuditMapper.selectPage(any(), any()))
                .thenAnswer(
                        invocation -> {
                            Page<ShopAudit> argPage = invocation.getArgument(0);
                            argPage.setRecords(Collections.singletonList(audit));
                            argPage.setTotal(1);
                            return argPage;
                        });

        when(shopMapper.selectById(10L)).thenReturn(shop);

        PageResult<ShopAuditListItemDTO> result = shopAuditService.listAudits(0, 1, 10);

        assertNotNull(result);
        assertEquals(1, result.getRecords().size());
        assertEquals(1L, result.getTotal());
        assertEquals("旧店名", result.getRecords().get(0).getShopName());
        assertEquals("新店名", result.getRecords().get(0).getNewShopName());
    }
}
