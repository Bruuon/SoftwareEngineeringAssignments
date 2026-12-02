package elm.shop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.common.PageResult;
import elm.common.exception.ParamException;
import elm.shop.dto.ShopListItemDTO;
import elm.shop.dto.ShopUpdateDTO;
import elm.shop.entity.Shop;
import elm.shop.mapper.ShopMapper;
import elm.shop.service.impl.ShopServiceImpl;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.Collections;

/**
 * 店铺的起送价与配送费配置。商家在店铺信息里设，顾客在店铺列表里看。
 * 其余店铺用例在 ShopServiceTest。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("店铺起送价与配送费 ShopService")
class ShopDeliveryConfigTest {

    private static final long MERCHANT = 5L;
    private static final long SHOP = 7L;

    @Mock private ShopMapper shopMapper;

    /** CR-7 后 updateShop 会查审核表；费用字段不走审核，这里只需让它有 mock */
    @Mock private elm.shop.mapper.ShopAuditMapper shopAuditMapper;

    @InjectMocks private ShopServiceImpl shopService;

    @InjectMocks private ShopCatalog catalog;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), Shop.class);
    }

    @BeforeEach
    void setUp() {
        when(shopMapper.selectById(SHOP)).thenReturn(shop());
        when(shopMapper.lockById(SHOP)).thenReturn(shop());
    }

    @Test
    @DisplayName("商家可设置起送价与配送费")
    void updateShop_appliesFees() {
        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setMinOrderAmount(new BigDecimal("20.00"));
        dto.setDeliveryFee(new BigDecimal("3.50"));

        shopService.updateShop(dto, SHOP, MERCHANT);

        ArgumentCaptor<Shop> captor = ArgumentCaptor.forClass(Shop.class);
        verify(shopMapper).updateById(captor.capture());
        assertEquals(0, new BigDecimal("20.00").compareTo(captor.getValue().getMinOrderAmount()));
        assertEquals(0, new BigDecimal("3.50").compareTo(captor.getValue().getDeliveryFee()));
    }

    @Test
    @DisplayName("没传的费用字段保持原值")
    void updateShop_keepsFeesWhenAbsent() {
        // 改电话是直接落库的字段（改名会走 CR-7 审核，不落 shops）
        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setPhone("13900139009");

        shopService.updateShop(dto, SHOP, MERCHANT);

        ArgumentCaptor<Shop> captor = ArgumentCaptor.forClass(Shop.class);
        verify(shopMapper).updateById(captor.capture());
        assertEquals(0, new BigDecimal("15.00").compareTo(captor.getValue().getMinOrderAmount()));
        assertEquals(0, new BigDecimal("2.00").compareTo(captor.getValue().getDeliveryFee()));
    }

    @Test
    @DisplayName("起送价与配送费不能为负；0 表示不设")
    void updateShop_rejectsNegativeFees() {
        ShopUpdateDTO negativeMin = new ShopUpdateDTO();
        negativeMin.setMinOrderAmount(new BigDecimal("-1"));
        assertThrows(
                ParamException.class, () -> shopService.updateShop(negativeMin, SHOP, MERCHANT));

        ShopUpdateDTO negativeFee = new ShopUpdateDTO();
        negativeFee.setDeliveryFee(new BigDecimal("-0.01"));
        assertThrows(
                ParamException.class, () -> shopService.updateShop(negativeFee, SHOP, MERCHANT));

        ShopUpdateDTO zero = new ShopUpdateDTO();
        zero.setMinOrderAmount(BigDecimal.ZERO);
        zero.setDeliveryFee(BigDecimal.ZERO);
        shopService.updateShop(zero, SHOP, MERCHANT);

        verify(shopMapper).updateById(any());
    }

    @Test
    @DisplayName("顾客端店铺列表带出起送价与配送费")
    void listAvailableShops_exposesFees() {
        when(shopMapper.selectPage(any(), any()))
                .thenAnswer(
                        inv -> {
                            Page<Shop> p = inv.getArgument(0);
                            p.setRecords(Collections.singletonList(shop()));
                            p.setTotal(1);
                            return p;
                        });

        PageResult<ShopListItemDTO> result = catalog.listAvailableShops(null, 1, 10);

        ShopListItemDTO dto = result.getRecords().get(0);
        assertEquals(0, new BigDecimal("15.00").compareTo(dto.getMinOrderAmount()));
        assertEquals(0, new BigDecimal("2.00").compareTo(dto.getDeliveryFee()));
    }

    private static Shop shop() {
        Shop s = new Shop();
        s.setId(SHOP);
        s.setMerchantId(MERCHANT);
        s.setShopName("A 店");
        s.setAddress("地址");
        s.setPhone("0571-0000000");
        s.setAuditStatus(1);
        s.setBusinessStatus(1);
        s.setPlatformStatus(1);
        s.setMinOrderAmount(new BigDecimal("15.00"));
        s.setDeliveryFee(new BigDecimal("2.00"));
        return s;
    }
}
