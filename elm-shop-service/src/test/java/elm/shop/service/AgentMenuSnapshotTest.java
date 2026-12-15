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
        var categories = mock(CategoryService.class);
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

    @Test
    void includesShopCategoryAndSetmealDescriptionsAndIncludedDishes() {
        var catalog = mock(ShopCatalog.class);
        var dishes = mock(DishService.class);
        var meals = mock(SetmealService.class);
        var flavors = mock(ProductFlavors.class);
        var categories = mock(CategoryService.class);

        var shop = new ShopListItemDTO();
        shop.setId(900004L);
        shop.setBusinessStatus(1);
        shop.setShopName("川香小馆");
        shop.setDescription("免配送费的川菜馆");
        shop.setMinOrderAmount(new BigDecimal("30"));
        shop.setDeliveryFee(BigDecimal.ZERO);

        var dishCategory = new CategoryResponseDTO();
        dishCategory.setId(900009L);
        dishCategory.setName("招牌川菜");
        var mealCategory = new CategoryResponseDTO();
        mealCategory.setId(900011L);
        mealCategory.setName("双人套餐");

        var dish = new ProductResponseDTO();
        dish.setId(900016L);
        dish.setCategoryId(900009L);
        dish.setName("麻婆豆腐");
        dish.setDescription("麻辣鲜香");
        dish.setPrice(new BigDecimal("18.00"));
        dish.setStock(20);

        var item1 = new SetmealResponseDTO.Item();
        item1.setDishId(900017L);
        item1.setDishName("回锅肉");
        item1.setCopies(1);
        var item2 = new SetmealResponseDTO.Item();
        item2.setDishId(900016L);
        item2.setDishName("麻婆豆腐");
        item2.setCopies(1);

        var meal = new SetmealResponseDTO();
        meal.setId(900004L);
        meal.setCategoryId(900011L);
        meal.setName("川味双人餐");
        meal.setDescription("回锅肉、麻婆豆腐、两碗米饭");
        meal.setPrice(new BigDecimal("68.00"));
        meal.setDishes(List.of(item1, item2));

        when(catalog.listAvailableShops(1, 1, 100))
                .thenReturn(new PageResult<>(List.of(shop), 1L, 1, 100));
        when(categories.listByShopId(eq(900004L), isNull()))
                .thenThrow(new elm.common.exception.ParamException("分类类型不能为空"));
        when(categories.listByShopId(900004L, 1)).thenReturn(List.of(dishCategory));
        when(categories.listByShopId(900004L, 2)).thenReturn(List.of(mealCategory));
        when(dishes.listProducts(eq(900004L), isNull(), any(), eq(false)))
                .thenReturn(new PageResult<>(List.of(dish), 1L, 1, 100));
        when(meals.listSetmeals(900004L, false, 1, 100))
                .thenReturn(new PageResult<>(List.of(meal), 1L, 1, 100));
        when(flavors.list(900016L)).thenReturn(List.of());

        var snapshot =
                new AgentMenuSnapshot(
                        catalog, dishes, meals, flavors, categories, new ObjectMapper());
        var result = snapshot.read(null);

        assertEquals("免配送费的川菜馆", result.at("/0/shopDescription").asText());
        assertEquals("招牌川菜", result.at("/0/items/0/categoryName").asText());
        assertEquals("双人套餐", result.at("/0/items/1/categoryName").asText());
        assertEquals("回锅肉、麻婆豆腐、两碗米饭", result.at("/0/items/1/description").asText());
        assertEquals("回锅肉", result.at("/0/items/1/dishes/0/dishName").asText());
        assertEquals(1, result.at("/0/items/1/dishes/0/copies").asInt());
    }
}
