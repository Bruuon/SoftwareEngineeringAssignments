package elm.shop.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageResult;
import elm.shop.dto.*;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

class AgentMenuSnapshotTest {
    @Test
    void preservesPricesFlavorsAndAvailableSetmeals() {
        var catalog = mock(ShopCatalog.class);
        var dishes = mock(DishService.class);
        var meals = mock(SetmealService.class);
        var flavors = mock(ProductFlavors.class);
        var shop = new ShopListItemDTO();
        shop.setId(42L);
        shop.setBusinessStatus(1);
        shop.setShopName("面馆");
        shop.setMinOrderAmount(new BigDecimal("20"));
        shop.setDeliveryFee(new BigDecimal("3"));
        var dish = new ProductResponseDTO();
        dish.setId(7L);
        dish.setStock(2);
        dish.setName("牛肉面");
        dish.setPrice(new BigDecimal("18.50"));
        dish.setCategoryId(4L);
        var soldOut = new ProductResponseDTO();
        soldOut.setStock(0);
        var meal = new SetmealResponseDTO();
        meal.setId(8L);
        meal.setName("单人套餐");
        meal.setPrice(new BigDecimal("23"));
        meal.setCategoryId(6L);
        var flavor = new ProductFlavorDTO();
        flavor.setName("辣度");
        flavor.setValue("微辣");
        when(flavors.list(7L)).thenReturn(List.of(flavor));
        when(catalog.listAvailableShops(1, 1, 100))
                .thenReturn(new PageResult<>(List.of(shop), 1L, 1, 100));
        when(dishes.listProducts(eq(42L), isNull(), any(), eq(false)))
                .thenReturn(new PageResult<>(List.of(dish, soldOut), 2L, 1, 100));
        when(meals.listSetmeals(42L, false, 1, 100))
                .thenReturn(new PageResult<>(List.of(meal), 1L, 1, 100));
        var snapshot = new AgentMenuSnapshot(catalog, dishes, meals, flavors, new ObjectMapper());
        var result = snapshot.read(null);
        assertEquals("面馆", result.at("/0/shopName").asText());
        assertEquals(2, result.at("/0/items").size());
        assertEquals(2, result.at("/0/items/1/itemType").asInt());
        assertEquals("辣度", result.at("/0/items/0/flavors/0/name").asText());
        assertEquals(18.50, result.at("/0/items/0/price").asDouble());
    }
}
