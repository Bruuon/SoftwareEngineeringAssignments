package elm.shop.controller;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.exception.BusinessException;
import elm.shop.entity.Dish;
import elm.shop.entity.Shop;
import elm.shop.service.DishService;
import elm.shop.service.SetmealService;
import elm.shop.service.ShopCatalogCache;
import elm.shop.service.ShopOwnership;
import elm.shop.service.ShopService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

@WebMvcTest(ShopInternalController.class)
class ShopInternalControllerTest {

    private final MockMvc mvc;

    @MockBean private ShopService shops;

    @MockBean private DishService dishes;

    @MockBean private SetmealService setmeals;

    @MockBean private ShopOwnership ownership;

    @MockBean private ShopCatalogCache catalogCache;

    @Autowired
    ShopInternalControllerTest(MockMvc mvc) {
        this.mvc = mvc;
    }

    @Test
    void shopSnapshotContainsTheCheckoutRules() throws Exception {
        Shop shop = new Shop();
        shop.setShopName("面馆");
        shop.setMerchantId(31L);
        shop.setMinOrderAmount(new BigDecimal("15.00"));
        shop.setDeliveryFee(new BigDecimal("2.50"));
        shop.setBusinessStatus(2);
        when(shops.getById(7L)).thenReturn(shop);
        when(catalogCache.readDirectory(
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenAnswer(
                        inv ->
                                ((java.util.function.Supplier<?>) inv.getArgument(2)).get());

        mvc.perform(get("/internal/shop/shops/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shopName").value("面馆"))
                .andExpect(jsonPath("$.minOrderAmount").value(15))
                .andExpect(jsonPath("$.deliveryFee").value(2.5))
                .andExpect(jsonPath("$.unavailableReason").value("该店铺临时闭店中，不可下单"))
                .andExpect(jsonPath("$.merchantId").value(31));
        org.mockito.Mockito.verify(catalogCache)
                .readDirectory(
                        org.mockito.ArgumentMatchers.eq("trade-shop:7"),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
    }

    @Test
    void itemSnapshotKeepsOnlyTheFieldsTradeUses() throws Exception {
        Dish dish = new Dish();
        dish.setId(9L);
        dish.setShopId(7L);
        dish.setCategoryId(3L);
        dish.setPrice(new BigDecimal("7.50"));
        dish.setStock(4);
        when(dishes.getById(9L)).thenReturn(dish);

        mvc.perform(get("/internal/shop/items/1/9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryId").value(3))
                .andExpect(jsonPath("$.price").value(7.5))
                .andExpect(jsonPath("$.stock").value(4))
                .andExpect(jsonPath("$.deleted").doesNotExist());

        mvc.perform(get("/internal/shop/items/2/11"))
                .andExpect(status().isOk())
                .andExpect(content().string(""));
    }

    @Test
    void failedStockWritePreservesTheConflictStatusAndMessage() throws Exception {
        doThrow(new BusinessException("商品不存在或库存不足")).when(dishes).deductStock(9L, 5);

        mvc.perform(post("/internal/shop/dishes/9/deductions").param("quantity", "5"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("商品不存在或库存不足"));
    }
}
