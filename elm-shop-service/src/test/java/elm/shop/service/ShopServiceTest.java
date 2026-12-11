package elm.shop.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.common.PageResult;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.shop.dto.ShopCreateDTO;
import elm.shop.dto.ShopListItemDTO;
import elm.shop.dto.ShopMapPointDTO;
import elm.shop.dto.ShopResponseDTO;
import elm.shop.dto.ShopUpdateDTO;
import elm.shop.entity.Shop;
import elm.shop.mapper.ShopMapper;
import elm.shop.service.impl.ShopServiceImpl;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@ExtendWith(MockitoExtension.class)
@DisplayName("Shop Service Test")
public class ShopServiceTest {

    @Mock private ShopMapper shopMapper;

    @Mock private elm.shop.mapper.ShopAuditMapper shopAuditMapper;

    private ShopServiceImpl shopService;

    @org.junit.jupiter.api.BeforeEach
    void createService() {
        shopService = new ShopServiceImpl(java.time.Clock.systemUTC(), shopMapper, shopAuditMapper);
    }

    /**
     * MyBatis-Plus 的 LambdaQueryWrapper 依赖实体的元数据缓存。
     * 纯 Mockito 单测不会启动 Spring 上下文，需要手动初始化一次。
     * 否则调用 Shop::getAuditStatus 这类 lambda 会抛
     * "can not find lambda cache for this entity"。
     */
    @InjectMocks private ShopCatalog catalog;

    @BeforeAll
    static void initMybatisPlusMeta() {
        Configuration configuration = new Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(configuration, ""), Shop.class);
    }

    @Test
    void merchantShopListRequiresOwnerAndReturnsOwnShopDetails() {
        assertThrows(ParamException.class, () -> shopService.getShopList(null));
        Shop shop = new Shop();
        shop.setShopName("演示店");
        when(shopMapper.selectList(any())).thenReturn(List.of(shop));
        assertEquals("演示店", shopService.getShopList(4L).get(0).getShopName());
    }

    // ==================== Create Shop ====================

    @Test
    @DisplayName("create shop success")
    void createShop_success() {
        Long merchantId = 1L;
        ShopCreateDTO dto = new ShopCreateDTO();
        dto.setShopName("TestShop");
        dto.setAddress("Beijing Chaoyang");
        dto.setPhone("13900139000");
        dto.setLongitude(new BigDecimal("116.4040002"));
        dto.setLatitude(new BigDecimal("39.915"));
        when(shopMapper.insert(any()))
                .thenAnswer(
                        invocation -> {
                            Shop shop = invocation.getArgument(0);
                            shop.setId(1L);
                            return 1;
                        });

        Long shopId = shopService.createShop(dto, merchantId);

        assertNotNull(shopId);
        assertEquals(1L, shopId);
        verify(shopMapper, times(1))
                .insert(
                        argThat(
                                shop ->
                                        shop.getMerchantId().equals(merchantId)
                                                && shop.getShopName().equals("TestShop")
                                                && new BigDecimal("116.404000").equals(shop.getLongitude())
                                                && new BigDecimal("39.915000").equals(shop.getLatitude())
                                                && shop.getAuditStatus() == 0
                                                && shop.getBusinessStatus() == 0
                                                && shop.getPlatformStatus() == 1));
    }

    @Test
    void createShopRejectsMissingPartialOrOutOfRangeLocation() {
        ShopCreateDTO dto = new ShopCreateDTO();
        dto.setShopName("测试小馆");
        dto.setAddress("旧地址");

        assertThrows(ParamException.class, () -> shopService.createShop(dto, 1L));
        dto.setLongitude(new BigDecimal("116.404"));
        assertThrows(ParamException.class, () -> shopService.createShop(dto, 1L));
        dto.setLatitude(new BigDecimal("90.0000001"));
        assertThrows(ParamException.class, () -> shopService.createShop(dto, 1L));
        verify(shopMapper, never()).insert(any());
    }

    @Test
    void mapPointsRequireCoordinatesApprovalPlatformEnablementAndAnOpenShop() {
        Shop shop = new Shop();
        shop.setId(8L);
        shop.setBusinessStatus(1);
        shop.setLongitude(new BigDecimal("116.404"));
        shop.setLatitude(new BigDecimal("39.915"));
        when(shopMapper.selectList(any())).thenAnswer(invocation -> {
            LambdaQueryWrapper<Shop> query = invocation.getArgument(0);
            String filter = query.getSqlSegment();
            assertTrue(filter.contains("audit_status = #{ew.paramNameValuePairs.MPGENVAL1}"), filter);
            assertTrue(filter.contains("platform_status = #{ew.paramNameValuePairs.MPGENVAL2}"), filter);
            assertTrue(filter.contains("business_status = #{ew.paramNameValuePairs.MPGENVAL3}"), filter);
            assertTrue(filter.contains("longitude IS NOT NULL AND latitude IS NOT NULL"), filter);
            assertEquals(1, query.getParamNameValuePairs().get("MPGENVAL1"));
            assertEquals(1, query.getParamNameValuePairs().get("MPGENVAL2"));
            assertEquals(1, query.getParamNameValuePairs().get("MPGENVAL3"));
            return List.of(shop);
        });

        ShopMapPointDTO point = catalog.listMapPoints().get(0);
        assertEquals(8L, point.id());
        assertEquals(1, point.businessStatus());
        assertEquals(shop.getLongitude(), point.longitude());
        assertEquals(shop.getLatitude(), point.latitude());
    }

    @Test
    @DisplayName("create shop blank name throws ParamException")
    void createShop_blankName_throwsParamException() {
        ShopCreateDTO dto = new ShopCreateDTO();
        dto.setShopName("");

        assertThrows(ParamException.class, () -> shopService.createShop(dto, 1L));
        verify(shopMapper, never()).insert(any());
    }

    @Test
    @DisplayName("create shop null merchantId throws ParamException")
    void createShop_nullMerchantId_throwsParamException() {
        ShopCreateDTO dto = new ShopCreateDTO();
        dto.setShopName("TestShop");

        assertThrows(ParamException.class, () -> shopService.createShop(dto, null));
        verify(shopMapper, never()).insert(any());
    }

    // ==================== Ownership Check ====================

    @Test
    @DisplayName("assertOwnedBy passes")
    void assertOwnedBy_pass() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(merchantId);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        assertDoesNotThrow(() -> shopService.assertOwnedBy(shopId, merchantId));
        verify(shopMapper, times(1)).selectById(shopId);
    }

    @Test
    @DisplayName("assertOwnedBy null shopId throws ParamException")
    void assertOwnedBy_nullShopId_throwsParamException() {
        assertThrows(ParamException.class, () -> shopService.assertOwnedBy(null, 1L));
        verify(shopMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("assertOwnedBy null merchantId throws ParamException")
    void assertOwnedBy_nullMerchantId_throwsParamException() {
        assertThrows(ParamException.class, () -> shopService.assertOwnedBy(1L, null));
        verify(shopMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("assertOwnedBy shop not found throws NotFoundException")
    void assertOwnedBy_shopNotFound_throwsNotFoundException() {
        Long shopId = 999L;
        Long merchantId = 1L;

        when(shopMapper.selectById(shopId)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> shopService.assertOwnedBy(shopId, merchantId));
        verify(shopMapper, times(1)).selectById(shopId);
    }

    @Test
    @DisplayName("assertOwnedBy shop not owned throws ForbiddenException")
    void assertOwnedBy_shopNotOwned_throwsForbiddenException() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(2L);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        assertThrows(ForbiddenException.class, () -> shopService.assertOwnedBy(shopId, merchantId));
        verify(shopMapper, times(1)).selectById(shopId);
    }

    @Test
    @DisplayName("getOwnedShop passes and returns shop")
    void getOwnedShop_pass_returnsShop() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(merchantId);
        shop.setShopName("TestShop");
        shop.setBusinessStatus(3);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        Shop result = shopService.getOwnedShop(shopId, merchantId);

        assertNotNull(result);
        assertEquals(shopId, result.getId());
        assertEquals("TestShop", result.getShopName());
        assertEquals(3, result.getBusinessStatus());
        verify(shopMapper, times(1)).selectById(shopId);
    }

    @Test
    @DisplayName("getById shop exists returns shop")
    void getById_shopExists_returnsShop() {
        Long shopId = 1L;
        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setShopName("TestShop");

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        Shop result = shopService.getById(shopId);

        assertNotNull(result);
        assertEquals(shopId, result.getId());
        verify(shopMapper, times(1)).selectById(shopId);
    }

    @Test
    @DisplayName("getById shop not found throws NotFoundException")
    void getById_shopNotFound_throwsNotFoundException() {
        Long shopId = 999L;

        when(shopMapper.selectById(shopId)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> shopService.getById(shopId));
        verify(shopMapper, times(1)).selectById(shopId);
    }

    @Test
    @DisplayName("getById null shopId throws ParamException")
    void getById_nullShopId_throwsParamException() {
        assertThrows(ParamException.class, () -> shopService.getById(null));
        verify(shopMapper, never()).selectById(any());
    }

    // ==================== Shop Status ====================

    @Test
    @DisplayName("close shop success")
    void closeShop_success() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(merchantId);
        shop.setBusinessStatus(1);

        when(shopMapper.lockById(shopId)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        shopService.closeShop(shopId, merchantId);

        verify(shopMapper).updateById(argThat(s -> s.getBusinessStatus() == 2));
        verify(shopMapper, times(1)).lockById(shopId);
    }

    @Test
    @DisplayName("closed shop cannot be temporarily closed")
    void closeShop_alreadyClosed_throwsParamException() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(merchantId);
        shop.setBusinessStatus(3);

        when(shopMapper.lockById(shopId)).thenReturn(shop);

        assertThrows(ParamException.class, () -> shopService.closeShop(shopId, merchantId));
        verify(shopMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("open shop success")
    void openShop_success() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(merchantId);
        shop.setBusinessStatus(2);
        shop.setAuditStatus(1);
        shop.setPlatformStatus(1);

        when(shopMapper.lockById(shopId)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        shopService.openShop(shopId, merchantId);

        verify(shopMapper).updateById(argThat(s -> s.getBusinessStatus() == 1));
    }

    @Test
    void restingShopCanOnlyOpenWhenApprovedAndEnabled() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(1L);
        shop.setBusinessStatus(0);
        shop.setAuditStatus(0);
        shop.setPlatformStatus(1);
        when(shopMapper.lockById(1L)).thenReturn(shop);

        assertThrows(ParamException.class, () -> shopService.openShop(1L, 1L));
        shop.setAuditStatus(1);
        shop.setPlatformStatus(0);
        assertThrows(ParamException.class, () -> shopService.openShop(1L, 1L));
        verify(shopMapper, never()).updateById(any());

        shop.setPlatformStatus(1);
        shopService.openShop(1L, 1L);
        verify(shopMapper).updateById(argThat(s -> s.getBusinessStatus() == 1));
    }

    @Test
    @DisplayName("closed shop cannot be reopened")
    void openShop_alreadyClosed_throwsParamException() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(merchantId);
        shop.setBusinessStatus(3);

        when(shopMapper.lockById(shopId)).thenReturn(shop);

        assertThrows(ParamException.class, () -> shopService.openShop(shopId, merchantId));
        verify(shopMapper, never()).updateById(any());
    }

    // ==================== Shop Available Check ====================

    @Test
    @DisplayName("assertShopAvailable open passes")
    void assertShopAvailable_open_pass() {
        Long shopId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setAuditStatus(1);
        shop.setBusinessStatus(1);
        shop.setPlatformStatus(1);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        assertDoesNotThrow(() -> shopService.assertShopAvailable(shopId));
    }

    @Test
    @DisplayName("assertShopAvailable resting throws BusinessException")
    void assertShopAvailable_resting_throwsBusinessException() {
        Long shopId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setAuditStatus(1);
        shop.setBusinessStatus(0);
        shop.setPlatformStatus(1);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        assertThrows(BusinessException.class, () -> shopService.assertShopAvailable(shopId));
    }

    @Test
    @DisplayName("assertShopAvailable closed throws BusinessException")
    void assertShopAvailable_closed_throwsBusinessException() {
        Long shopId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setAuditStatus(1);
        shop.setBusinessStatus(3);
        shop.setPlatformStatus(1);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        assertThrows(BusinessException.class, () -> shopService.assertShopAvailable(shopId));
    }

    @Test
    @DisplayName("isAvailable open returns true")
    void isAvailable_open_returnsTrue() {
        Long shopId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setAuditStatus(1);
        shop.setBusinessStatus(1);
        shop.setPlatformStatus(1);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        assertTrue(shopService.isAvailable(shopId));
    }

    @Test
    @DisplayName("isAvailable temporarily closed returns false without throwing")
    void isAvailable_tempClosed_returnsFalse() {
        Long shopId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setAuditStatus(1);
        shop.setBusinessStatus(2);
        shop.setPlatformStatus(1);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        assertFalse(shopService.isAvailable(shopId));
    }

    @Test
    @DisplayName("isAvailable shop not found returns false")
    void isAvailable_shopNotFound_returnsFalse() {
        when(shopMapper.selectById(1L)).thenReturn(null);

        assertFalse(shopService.isAvailable(1L));
    }

    // ==================== Audit Shop ====================

    @Test
    @DisplayName("审核店铺拒绝")
    void auditShop_拒绝() {
        Long shopId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setAuditStatus(0);
        shop.setBusinessStatus(1); // 假设之前是营业中

        when(shopMapper.lockById(shopId)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        shopService.auditShop(shopId, 2, "不符合要求");

        verify(shopMapper)
                .updateById(argThat(s -> s.getAuditStatus() == 2 && s.getBusinessStatus() == 0));
    }

    @Test
    @DisplayName("audit shop reject")
    void auditShop_reject() {
        Long shopId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setAuditStatus(0);

        when(shopMapper.lockById(shopId)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        shopService.auditShop(shopId, 2, "reject");

        verify(shopMapper).updateById(argThat(s -> s.getAuditStatus() == 2));
    }

    @Test
    @DisplayName("audited shop cannot be audited again")
    void auditShop_alreadyAudited_throwsParamException() {
        Long shopId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setAuditStatus(1);

        when(shopMapper.lockById(shopId)).thenReturn(shop);

        assertThrows(ParamException.class, () -> shopService.auditShop(shopId, 1, "again"));
        verify(shopMapper, never()).updateById(any());
    }

    // ==================== Customer Shop List ====================

    @Test
    @DisplayName("listAvailableShops returns page result")
    void listAvailableShops_returnsPageResult() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(100L);
        shop.setShopName("DeliciousRestaurant");
        shop.setAddress("Beijing Chaoyang");
        shop.setPhone("010-8888");
        shop.setDescription("tasty");
        shop.setLogo("/logo.png");
        shop.setAuditStatus(1);
        shop.setBusinessStatus(1);
        shop.setPlatformStatus(1);

        when(shopMapper.selectPage(any(), any()))
                .thenAnswer(
                        invocation -> {
                            Page<Shop> p = invocation.getArgument(0);
                            p.setRecords(Collections.singletonList(shop));
                            p.setTotal(1);
                            return p;
                        });

        PageResult<ShopListItemDTO> result = catalog.listAvailableShops(null, 1, 10);

        assertNotNull(result);
        assertEquals(1, result.getRecords().size());
        assertEquals(1L, result.getTotal());
        assertEquals(1, result.getPage());
        assertEquals(10, result.getPageSize());

        ShopListItemDTO dto = result.getRecords().get(0);
        assertEquals(1L, dto.getId());
        assertEquals("DeliciousRestaurant", dto.getShopName());
        assertEquals("Beijing Chaoyang", dto.getAddress());
        assertEquals(1, dto.getBusinessStatus());
    }

    @Test
    @DisplayName("listAvailableShops null page params use defaults 1 and 10")
    void listAvailableShops_nullPageParams_useDefaults() {
        when(shopMapper.selectPage(any(), any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PageResult<ShopListItemDTO> result = catalog.listAvailableShops(null, null, null);

        assertEquals(1, result.getPage());
        assertEquals(10, result.getPageSize());
    }

    @Test
    @DisplayName("listAvailableShops invalid page params use defaults")
    void listAvailableShops_invalidPageParams_useDefaults() {
        when(shopMapper.selectPage(any(), any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PageResult<ShopListItemDTO> result = catalog.listAvailableShops(null, 0, -1);

        assertEquals(1, result.getPage());
        assertEquals(10, result.getPageSize());
    }

    @Test
    @DisplayName("listAvailableShops filter by status")
    void listAvailableShops_filterByStatus() {
        when(shopMapper.selectPage(any(), any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PageResult<ShopListItemDTO> result = catalog.listAvailableShops(1, 1, 10);

        assertNotNull(result);
        assertEquals(0, result.getRecords().size());
    }

    @Test
    @DisplayName("listAvailableShops empty result returns empty list")
    void listAvailableShops_emptyResult_returnsEmptyList() {
        when(shopMapper.selectPage(any(), any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PageResult<ShopListItemDTO> result = catalog.listAvailableShops(null, 1, 10);

        assertNotNull(result.getRecords());
        assertEquals(0, result.getRecords().size());
        assertEquals(0L, result.getTotal());
    }

    // ==================== 查询全部店铺 ====================

    @Test
    @DisplayName("查询全部店铺返回列表")
    void listAll_returnsShops() {
        Shop s1 = new Shop();
        s1.setId(1L);
        s1.setMerchantId(100L);
        s1.setShopName("店铺A");
        s1.setAuditStatus(1);
        s1.setBusinessStatus(1);
        s1.setPlatformStatus(1);

        Shop s2 = new Shop();
        s2.setId(2L);
        s2.setMerchantId(200L);
        s2.setShopName("店铺B");
        s2.setAuditStatus(0);
        s2.setBusinessStatus(0);
        s2.setPlatformStatus(1);

        when(shopMapper.selectList(any())).thenReturn(Arrays.asList(s1, s2));

        List<ShopResponseDTO> result = shopService.listAll();

        assertNotNull(result);
        assertEquals(2, result.size());
        assertEquals("店铺A", result.get(0).getShopName());
        assertEquals("店铺B", result.get(1).getShopName());
        verify(shopMapper, times(1)).selectList(any());
    }

    @Test
    @DisplayName("查询全部店铺：无数据返回空列表")
    void listAll_emptyList() {
        when(shopMapper.selectList(any())).thenReturn(Collections.emptyList());

        List<ShopResponseDTO> result = shopService.listAll();

        assertNotNull(result);
        assertEquals(0, result.size());
    }

    // ==================== 顾客侧店铺详情 ====================

    @Test
    @DisplayName("getCustomerShopDetail 返回店铺详情")
    void getCustomerShopDetail_returnsShop() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(100L);
        shop.setShopName("美味餐厅");
        shop.setAddress("北京朝阳");
        shop.setPhone("010-8888");
        shop.setDescription("好吃");
        shop.setAuditStatus(1);
        shop.setBusinessStatus(1);
        shop.setPlatformStatus(1);

        when(shopMapper.selectById(1L)).thenReturn(shop);

        ShopListItemDTO dto = catalog.getCustomerShopDetail(1L);

        assertNotNull(dto);
        assertEquals(1L, dto.getId());
        assertEquals("美味餐厅", dto.getShopName());
        assertEquals("北京朝阳", dto.getAddress());
        assertEquals(1, dto.getBusinessStatus());
    }

    @Test
    @DisplayName("getCustomerShopDetail shopId 为空抛 ParamException")
    void getCustomerShopDetail_nullShopId_throwsParamException() {
        assertThrows(ParamException.class, () -> catalog.getCustomerShopDetail(null));
        verify(shopMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("getCustomerShopDetail 店铺不存在抛 NotFoundException")
    void getCustomerShopDetail_shopNotFound_throwsNotFoundException() {
        when(shopMapper.selectById(999L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> catalog.getCustomerShopDetail(999L));
    }

    @Test
    @DisplayName("getCustomerShopDetail 未审核通过抛 NotFoundException")
    void getCustomerShopDetail_notApproved_throwsNotFoundException() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setAuditStatus(0);
        shop.setBusinessStatus(0);
        shop.setPlatformStatus(1);

        when(shopMapper.selectById(1L)).thenReturn(shop);

        assertThrows(NotFoundException.class, () -> catalog.getCustomerShopDetail(1L));
    }

    @Test
    @DisplayName("getCustomerShopDetail 平台停用抛 NotFoundException")
    void getCustomerShopDetail_platformDisabled_throwsNotFoundException() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setAuditStatus(1);
        shop.setBusinessStatus(1);
        shop.setPlatformStatus(0);

        when(shopMapper.selectById(1L)).thenReturn(shop);

        assertThrows(NotFoundException.class, () -> catalog.getCustomerShopDetail(1L));
    }

    @Test
    @DisplayName("getCustomerShopDetail 已关店抛 NotFoundException")
    void getCustomerShopDetail_closed_throwsNotFoundException() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setAuditStatus(1);
        shop.setBusinessStatus(3);
        shop.setPlatformStatus(1);

        when(shopMapper.selectById(1L)).thenReturn(shop);

        assertThrows(NotFoundException.class, () -> catalog.getCustomerShopDetail(1L));
    }

    @Test
    @DisplayName("getCustomerShopDetail 休息中仍可查看（顾客可浏览但不可下单）")
    void getCustomerShopDetail_resting_isVisible() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setShopName("休息中的店");
        shop.setAuditStatus(1);
        shop.setBusinessStatus(0);
        shop.setPlatformStatus(1);

        when(shopMapper.selectById(1L)).thenReturn(shop);

        ShopListItemDTO dto = catalog.getCustomerShopDetail(1L);

        assertNotNull(dto);
        assertEquals(0, dto.getBusinessStatus());
    }

    @Test
    @DisplayName("getCustomerShopDetail 临时闭店仍可查看")
    void getCustomerShopDetail_tempClosed_isVisible() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setShopName("临时闭店的店");
        shop.setAuditStatus(1);
        shop.setBusinessStatus(2);
        shop.setPlatformStatus(1);

        when(shopMapper.selectById(1L)).thenReturn(shop);

        ShopListItemDTO dto = catalog.getCustomerShopDetail(1L);

        assertNotNull(dto);
        assertEquals(2, dto.getBusinessStatus());
    }

    // ==================== 修改店铺后重新审核 ====================

    @Test
    @DisplayName("CR-7 待审核店铺改名直接生效，不产生变更审核记录")
    void updateShop_pendingAudit_keepsAuditStatus() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(1L);
        shop.setShopName("旧名");
        shop.setAddress("旧地址");
        shop.setAuditStatus(0);
        shop.setBusinessStatus(0);

        when(shopMapper.lockById(1L)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setShopName("新名");

        shopService.updateShop(dto, 1L, 1L);

        verify(shopMapper)
                .updateById(
                        argThat(
                                s ->
                                        s.getAuditStatus() == 0
                                                && s.getBusinessStatus() == 0
                                                && s.getShopName().equals("新名")));
        verify(shopAuditMapper, never()).insert(any());
    }

    @Test
    @DisplayName("CR-7 已通过店铺改名：写变更审核记录，shops 表保持旧值")
    void updateShop_approvedNameChanged_createsAuditRecord() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(1L);
        shop.setShopName("旧名");
        shop.setAddress("旧地址");
        shop.setAuditStatus(1);
        shop.setBusinessStatus(1);

        when(shopMapper.lockById(1L)).thenReturn(shop);

        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setShopName("新名");

        shopService.updateShop(dto, 1L, 1L);

        verify(shopAuditMapper)
                .insert(
                        argThat(
                                a ->
                                        a.getShopId().equals(1L)
                                                && a.getMerchantId().equals(1L)
                                                && "新名".equals(a.getNewShopName())
                                                && a.getStatus() == 0));
        verify(shopMapper, never()).updateById(any());
        assertEquals("旧名", shop.getShopName());
        assertEquals(1, shop.getAuditStatus());
    }

    @Test
    void approvedShopSubmitsLocationChangeWithOrWithoutAnAddressChange() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(1L);
        shop.setAddress("旧地址");
        shop.setAuditStatus(1);
        shop.setLongitude(new BigDecimal("116.4"));
        shop.setLatitude(new BigDecimal("39.9"));
        when(shopMapper.lockById(1L)).thenReturn(shop);

        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setLongitude(new BigDecimal("116.5"));
        dto.setLatitude(new BigDecimal("39.9"));
        shopService.updateShop(dto, 1L, 1L);
        verify(shopAuditMapper).insert(argThat(a -> a.getNewAddress() == null
                && new BigDecimal("116.500000").equals(a.getNewLongitude())
                && new BigDecimal("39.900000").equals(a.getNewLatitude())));

        dto.setAddress("新地址");
        dto.setLongitude(shop.getLongitude());
        shopService.updateShop(dto, 1L, 1L);
        verify(shopAuditMapper).insert(argThat(a -> "新地址".equals(a.getNewAddress())
                && new BigDecimal("116.400000").equals(a.getNewLongitude())));
        verify(shopMapper, never()).updateById(any());
        assertEquals("旧地址", shop.getAddress());
        assertEquals(new BigDecimal("116.4"), shop.getLongitude());
    }

    @Test
    void pendingLegacyShopCanAddLocationButCannotChangeAddressWithoutOne() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(1L);
        shop.setAddress("旧地址");
        shop.setAuditStatus(0);
        when(shopMapper.lockById(1L)).thenReturn(shop);

        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setAddress("新地址");
        assertThrows(ParamException.class, () -> shopService.updateShop(dto, 1L, 1L));
        assertEquals("旧地址", shop.getAddress());

        dto.setLongitude(new BigDecimal("116.4"));
        dto.setLatitude(new BigDecimal("39.9"));
        shopService.updateShop(dto, 1L, 1L);
        verify(shopMapper).updateById(shop);
        assertEquals("新地址", shop.getAddress());
        assertEquals(new BigDecimal("116.400000"), shop.getLongitude());
        verify(shopAuditMapper, never()).insert(any());
    }

    @Test
    @DisplayName("CR-7 已通过店铺同时改名和改配送费：名称进审核，配送费直接生效")
    void updateShop_approvedNameAndFee_splitsAuditAndDirect() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(1L);
        shop.setShopName("旧名");
        shop.setAddress("旧地址");
        shop.setAuditStatus(1);
        shop.setBusinessStatus(1);

        when(shopMapper.lockById(1L)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setShopName("新名");
        dto.setDeliveryFee(new java.math.BigDecimal("4.00"));

        shopService.updateShop(dto, 1L, 1L);

        verify(shopAuditMapper).insert(argThat(a -> "新名".equals(a.getNewShopName())));
        verify(shopMapper)
                .updateById(
                        argThat(
                                s ->
                                        s.getShopName().equals("旧名")
                                                && s.getAuditStatus() == 1
                                                && new java.math.BigDecimal("4.00")
                                                                .compareTo(s.getDeliveryFee())
                                                        == 0));
    }

    @Test
    @DisplayName("CR-7 已有待审核的变更申请时再改名报 409")
    void updateShop_pendingChangeExists_rejects() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(1L);
        shop.setShopName("旧名");
        shop.setAuditStatus(1);
        shop.setBusinessStatus(1);

        when(shopMapper.lockById(1L)).thenReturn(shop);
        when(shopAuditMapper.selectOne(any())).thenReturn(new elm.shop.entity.ShopAudit());

        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setShopName("新名");

        assertThrows(BusinessException.class, () -> shopService.updateShop(dto, 1L, 1L));
        verify(shopAuditMapper, never()).insert(any());
        verify(shopMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("已通过店铺只改电话：直接生效，不进审核")
    void updateShop_approvedPhoneOnly_keepsAuditStatus() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(1L);
        shop.setShopName("旧名");
        shop.setAddress("旧地址");
        shop.setPhone("13900139000");
        shop.setAuditStatus(1);
        shop.setBusinessStatus(1);

        when(shopMapper.lockById(1L)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setPhone("13900139001");

        shopService.updateShop(dto, 1L, 1L);

        verify(shopMapper)
                .updateById(
                        argThat(
                                s ->
                                        s.getAuditStatus() == 1
                                                && s.getBusinessStatus() == 1
                                                && s.getPhone().equals("13900139001")));
        verify(shopAuditMapper, never()).insert(any());
    }

    @Test
    @DisplayName("已拒绝店铺修改即重新提交：直接改并重置为待审核（SRS 允许修改后重提）")
    void updateShop_rejected_resetsToPending() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(1L);
        shop.setShopName("旧名");
        shop.setAuditStatus(2);
        shop.setBusinessStatus(0);
        shop.setRejectReason("资质不全");

        when(shopMapper.lockById(1L)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setPhone("13900139002");

        shopService.updateShop(dto, 1L, 1L);

        verify(shopMapper)
                .updateById(
                        argThat(
                                s ->
                                        s.getAuditStatus() == 0
                                                && s.getBusinessStatus() == 0
                                                && s.getRejectReason() == null));
        verify(shopAuditMapper, never()).insert(any());
    }

    @Test
    @DisplayName("创建店铺电话格式不正确抛 ParamException")
    void createShop_invalidPhone_throwsParamException() {
        ShopCreateDTO dto = new ShopCreateDTO();
        dto.setShopName("测试店铺");
        dto.setPhone("abc");

        assertThrows(ParamException.class, () -> shopService.createShop(dto, 1L));
        verify(shopMapper, never()).insert(any());
    }

    @Test
    @DisplayName("创建店铺手机号合法")
    void createShop_validMobilePhone_success() {
        ShopCreateDTO dto = new ShopCreateDTO();
        dto.setShopName("测试店铺");
        dto.setAddress("测试地址");
        dto.setPhone("13900139000");
        dto.setLongitude(new BigDecimal("116.404"));
        dto.setLatitude(new BigDecimal("39.915"));

        when(shopMapper.insert(any()))
                .thenAnswer(
                        inv -> {
                            Shop s = inv.getArgument(0);
                            s.setId(1L);
                            return 1;
                        });

        assertDoesNotThrow(() -> shopService.createShop(dto, 1L));
    }

    @Test
    @DisplayName("修改店铺电话格式不正确抛 ParamException")
    void updateShop_invalidPhone_throwsParamException() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(1L);
        shop.setAuditStatus(1);
        shop.setBusinessStatus(1);

        when(shopMapper.lockById(1L)).thenReturn(shop);

        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setPhone("abc");

        assertThrows(ParamException.class, () -> shopService.updateShop(dto, 1L, 1L));
        verify(shopMapper, never()).updateById(any());
    }
}
