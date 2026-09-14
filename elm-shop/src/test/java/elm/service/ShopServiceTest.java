package elm.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import elm.common.PageResult;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.ShopCreateDTO;
import elm.dto.ShopListItemDTO;
import elm.dto.ShopUpdateDTO;
import elm.entity.Shop;
import elm.mapper.ShopMapper;
import elm.service.impl.ShopServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("店铺 Service 测试")
public class ShopServiceTest {

    @Mock
    private ShopMapper shopMapper;

    @InjectMocks
    private ShopServiceImpl shopService;

    // ==================== 创建店铺 ====================

    @Test
    @DisplayName("创建店铺成功")
    void createShop_成功() {
        Long merchantId = 1L;
        ShopCreateDTO dto = new ShopCreateDTO();
        dto.setShopName("测试店铺");
        dto.setAddress("北京市朝阳区");
        dto.setPhone("010-88888888");

        when(shopMapper.insert(any())).thenAnswer(invocation -> {
            Shop shop = invocation.getArgument(0);
            shop.setId(1L);
            return 1;
        });

        Long shopId = shopService.createShop(dto, merchantId);

        assertNotNull(shopId);
        assertEquals(1L, shopId);
        verify(shopMapper, times(1)).insert(argThat(shop ->
                shop.getMerchantId().equals(merchantId) &&
                shop.getShopName().equals("测试店铺") &&
                shop.getAuditStatus() == 0 &&
                shop.getBusinessStatus() == 0 &&
                shop.getPlatformStatus() == 1
        ));
    }

    @Test
    @DisplayName("创建店铺店铺名称为空抛出 ParamException")
    void createShop_店铺名称为空_抛出ParamException() {
        ShopCreateDTO dto = new ShopCreateDTO();
        dto.setShopName("");

        assertThrows(ParamException.class, () -> shopService.createShop(dto, 1L));
        verify(shopMapper, never()).insert(any());
    }

    @Test
    @DisplayName("创建店铺 merchantId 为空抛出 ParamException")
    void createShop_merchantId为空_抛出ParamException() {
        ShopCreateDTO dto = new ShopCreateDTO();
        dto.setShopName("测试店铺");

        assertThrows(ParamException.class, () -> shopService.createShop(dto, null));
        verify(shopMapper, never()).insert(any());
    }

    // ==================== 归属校验 ====================

    @Test
    @DisplayName("assertOwnedBy 校验通过")
    void assertOwnedBy_校验通过() {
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
    @DisplayName("assertOwnedBy shopId 为空抛出 ParamException")
    void assertOwnedBy_shopId为空_抛出ParamException() {
        assertThrows(ParamException.class, () -> shopService.assertOwnedBy(null, 1L));
        verify(shopMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("assertOwnedBy merchantId 为空抛出 ParamException")
    void assertOwnedBy_merchantId为空_抛出ParamException() {
        assertThrows(ParamException.class, () -> shopService.assertOwnedBy(1L, null));
        verify(shopMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("assertOwnedBy 店铺不存在抛出 NotFoundException")
    void assertOwnedBy_店铺不存在_抛出NotFoundException() {
        Long shopId = 999L;
        Long merchantId = 1L;

        when(shopMapper.selectById(shopId)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> shopService.assertOwnedBy(shopId, merchantId));
        verify(shopMapper, times(1)).selectById(shopId);
    }

    @Test
    @DisplayName("assertOwnedBy 店铺不属于该商家抛出 ForbiddenException")
    void assertOwnedBy_店铺不属于该商家_抛出ForbiddenException() {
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
    @DisplayName("getOwnedShop 校验通过返回店铺")
    void getOwnedShop_校验通过_返回店铺() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(merchantId);
        shop.setShopName("测试店铺");
        shop.setBusinessStatus(3);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        Shop result = shopService.getOwnedShop(shopId, merchantId);

        assertNotNull(result);
        assertEquals(shopId, result.getId());
        assertEquals("测试店铺", result.getShopName());
        assertEquals(3, result.getBusinessStatus());
        verify(shopMapper, times(2)).selectById(shopId);
    }

    @Test
    @DisplayName("getById 店铺存在返回店铺")
    void getById_店铺存在_返回店铺() {
        Long shopId = 1L;
        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setShopName("测试店铺");

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        Shop result = shopService.getById(shopId);

        assertNotNull(result);
        assertEquals(shopId, result.getId());
        verify(shopMapper, times(1)).selectById(shopId);
    }

    @Test
    @DisplayName("getById 店铺不存在抛出 NotFoundException")
    void getById_店铺不存在_抛出NotFoundException() {
        Long shopId = 999L;

        when(shopMapper.selectById(shopId)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> shopService.getById(shopId));
        verify(shopMapper, times(1)).selectById(shopId);
    }

    @Test
    @DisplayName("getById shopId 为空抛出 ParamException")
    void getById_shopId为空_抛出ParamException() {
        assertThrows(ParamException.class, () -> shopService.getById(null));
        verify(shopMapper, never()).selectById(any());
    }

    // ==================== 店铺状态 ====================

    @Test
    @DisplayName("临时闭店成功")
    void closeShop_成功() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(merchantId);
        shop.setBusinessStatus(1);

        when(shopMapper.selectById(shopId)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        shopService.closeShop(shopId, merchantId);

        verify(shopMapper).updateById(argThat(s ->
                s.getBusinessStatus() == 2
        ));
        verify(shopMapper, times(2)).selectById(shopId);
    }

    @Test
    @DisplayName("已关店不能临时闭店")
    void closeShop_已关店_抛出ParamException() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(merchantId);
        shop.setBusinessStatus(3);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        assertThrows(ParamException.class, () -> shopService.closeShop(shopId, merchantId));
        verify(shopMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("恢复营业成功")
    void openShop_成功() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(merchantId);
        shop.setBusinessStatus(2);

        when(shopMapper.selectById(shopId)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        shopService.openShop(shopId, merchantId);

        verify(shopMapper).updateById(argThat(s ->
                s.getBusinessStatus() == 1
        ));
    }

    @Test
    @DisplayName("已关店不能恢复营业")
    void openShop_已关店_抛出ParamException() {
        Long shopId = 1L;
        Long merchantId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setMerchantId(merchantId);
        shop.setBusinessStatus(3);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        assertThrows(ParamException.class, () -> shopService.openShop(shopId, merchantId));
        verify(shopMapper, never()).updateById(any());
    }

    // ==================== 店铺可下单校验 ====================

    @Test
    @DisplayName("assertShopAvailable 营业中通过")
    void assertShopAvailable_营业中_通过() {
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
    @DisplayName("assertShopAvailable 休息中抛出 BusinessException")
    void assertShopAvailable_休息中_抛出BusinessException() {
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
    @DisplayName("assertShopAvailable 已关店抛出 BusinessException")
    void assertShopAvailable_已关店_抛出BusinessException() {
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
    @DisplayName("isAvailable 营业中返回 true")
    void isAvailable_营业中_返回true() {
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
    @DisplayName("isAvailable 临时闭店返回 false 而不是抛异常")
    void isAvailable_临时闭店_返回false() {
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
    @DisplayName("isAvailable 店铺不存在返回 false")
    void isAvailable_店铺不存在_返回false() {
        when(shopMapper.selectById(1L)).thenReturn(null);

        assertFalse(shopService.isAvailable(1L));
    }

    // ==================== 审核店铺 ====================

    @Test
    @DisplayName("审核店铺通过")
    void auditShop_通过() {
        Long shopId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setAuditStatus(0);
        shop.setBusinessStatus(0);

        when(shopMapper.selectById(shopId)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        shopService.auditShop(shopId, 1, "通过");

        verify(shopMapper).updateById(argThat(s ->
                s.getAuditStatus() == 1 &&
                s.getBusinessStatus() == 0
        ));
    }

    @Test
    @DisplayName("审核店铺拒绝")
    void auditShop_拒绝() {
        Long shopId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setAuditStatus(0);

        when(shopMapper.selectById(shopId)).thenReturn(shop);
        when(shopMapper.updateById(any())).thenReturn(1);

        shopService.auditShop(shopId, 2, "不符合要求");

        verify(shopMapper).updateById(argThat(s ->
                s.getAuditStatus() == 2
        ));
    }

    @Test
    @DisplayName("已审核店铺不能重复审核")
    void auditShop_已审核_抛出ParamException() {
        Long shopId = 1L;

        Shop shop = new Shop();
        shop.setId(shopId);
        shop.setAuditStatus(1);

        when(shopMapper.selectById(shopId)).thenReturn(shop);

        assertThrows(ParamException.class, () -> shopService.auditShop(shopId, 1, "重复审核"));
        verify(shopMapper, never()).updateById(any());
    }

    // ==================== 顾客侧店铺列表 ====================

    @Test
    @DisplayName("listAvailableShops 返回分页结果")
    void listAvailableShops_返回分页结果() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setMerchantId(100L);
        shop.setShopName("美味餐厅");
        shop.setAddress("北京朝阳");
        shop.setPhone("010-8888");
        shop.setDescription("好吃");
        shop.setLogo("/logo.png");
        shop.setAuditStatus(1);
        shop.setBusinessStatus(1);
        shop.setPlatformStatus(1);

        Page<Shop> pageObj = new Page<>(1, 10);
        pageObj.setRecords(Collections.singletonList(shop));
        pageObj.setTotal(1);

        when(shopMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class)))
                .thenReturn(pageObj);

        PageResult<ShopListItemDTO> result = shopService.listAvailableShops(null, 1, 10);

        assertNotNull(result);
        assertEquals(1, result.getRecords().size());
        assertEquals(1L, result.getTotal());
        assertEquals(1, result.getPage());
        assertEquals(10, result.getPageSize());

        ShopListItemDTO dto = result.getRecords().get(0);
        assertEquals(1L, dto.getId());
        assertEquals("美味餐厅", dto.getShopName());
        assertEquals("北京朝阳", dto.getAddress());
        assertEquals(1, dto.getBusinessStatus());
    }

    @Test
    @DisplayName("listAvailableShops 分页参数为 null 时用默认值 1 和 10")
    void listAvailableShops_分页默认值() {
        Page<Shop> emptyPage = new Page<>(1, 10);
        emptyPage.setRecords(Collections.emptyList());
        emptyPage.setTotal(0);

        when(shopMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class)))
                .thenReturn(emptyPage);

        PageResult<ShopListItemDTO> result = shopService.listAvailableShops(null, null, null);

        assertEquals(1, result.getPage());
        assertEquals(10, result.getPageSize());
    }

    @Test
    @DisplayName("listAvailableShops 分页参数非法时用默认值")
    void listAvailableShops_分页越界用默认值() {
        Page<Shop> emptyPage = new Page<>(1, 10);
        emptyPage.setRecords(Collections.emptyList());
        emptyPage.setTotal(0);

        when(shopMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class)))
                .thenReturn(emptyPage);

        PageResult<ShopListItemDTO> result = shopService.listAvailableShops(null, 0, -1);

        assertEquals(1, result.getPage());
        assertEquals(10, result.getPageSize());
    }

    @Test
    @DisplayName("listAvailableShops 空结果返回空列表")
    void listAvailableShops_空结果() {
        Page<Shop> emptyPage = new Page<>(1, 10);
        emptyPage.setRecords(Collections.emptyList());
        emptyPage.setTotal(0);

        when(shopMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class)))
                .thenReturn(emptyPage);

        PageResult<ShopListItemDTO> result = shopService.listAvailableShops(null, 1, 10);

        assertNotNull(result.getRecords());
        assertEquals(0, result.getRecords().size());
        assertEquals(0L, result.getTotal());
    }
}