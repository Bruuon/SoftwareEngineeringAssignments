package elm.shop.service;

import static elm.shop.domain.CatalogStatus.DISH_CATEGORY;
import static elm.shop.domain.CatalogStatus.SETMEAL_CATEGORY;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.ShopStatus;
import elm.common.exception.NotFoundException;
import elm.shop.dto.CategoryResponseDTO;
import elm.shop.dto.ShopListItemDTO;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

@Service
public class AgentMenuSnapshot {
    private final ShopCatalog catalog;
    private final DishService dishes;
    private final SetmealService setmeals;
    private final ProductFlavors flavors;
    private final CategoryService categories;
    private final ObjectMapper json;

    public AgentMenuSnapshot(
            ShopCatalog catalog,
            DishService dishes,
            SetmealService setmeals,
            ProductFlavors flavors,
            ObjectMapper json) {
        this(catalog, dishes, setmeals, flavors, null, json);
    }

    @Autowired
    public AgentMenuSnapshot(
            ShopCatalog catalog,
            DishService dishes,
            SetmealService setmeals,
            ProductFlavors flavors,
            CategoryService categories,
            ObjectMapper json) {
        this.catalog = catalog;
        this.dishes = dishes;
        this.setmeals = setmeals;
        this.flavors = flavors;
        this.categories = categories;
        this.json = json;
    }

    public JsonNode read(Long id) {
        ArrayNode result = json.createArrayNode();
        List<ShopListItemDTO> shops;
        if (id == null) {
            shops =
                    allPages(
                            page ->
                                    catalog.listAvailableShops(
                                            ShopStatus.BUSINESS_OPEN, page, 100));
        } else {
            try {
                shops = List.of(catalog.getCustomerShopDetail(id));
            } catch (NotFoundException absent) {
                return result;
            }
        }
        for (var shop : shops) {
            if (shop.getBusinessStatus() != ShopStatus.BUSINESS_OPEN) {
                continue;
            }
            var row =
                    result.addObject()
                            .put("shopId", shop.getId())
                            .put("open", true)
                            .put("shopName", shop.getShopName())
                            .put("minOrderAmount", shop.getMinOrderAmount())
                            .put("deliveryFee", shop.getDeliveryFee());
            if (shop.getDescription() != null && !shop.getDescription().isBlank()) {
                row.put("shopDescription", shop.getDescription());
            }
            Map<Long, String> categoryNames = new HashMap<>();
            if (categories != null) {
                for (int categoryType : List.of(DISH_CATEGORY, SETMEAL_CATEGORY)) {
                    List<CategoryResponseDTO> categoryList =
                            categories.listByShopId(shop.getId(), categoryType);
                    if (categoryList != null) {
                        for (var category : categoryList) {
                            if (category.getId() != null && category.getName() != null) {
                                categoryNames.put(category.getId(), category.getName());
                            }
                        }
                    }
                }
            }
            var items = row.putArray("items");
            for (var dish :
                    allPages(
                            page ->
                                    dishes.listProducts(
                                            shop.getId(), null, new PageQuery(page, 100), false))) {
                if (dish.getStock() != null && dish.getStock() <= 0) {
                    continue;
                }
                var item =
                        items.addObject()
                                .put("itemId", dish.getId())
                                .put("itemType", 1)
                                .put("categoryId", dish.getCategoryId())
                                .put("name", dish.getName())
                                .put("price", dish.getPrice())
                                .put("stock", dish.getStock())
                                .put("description", dish.getDescription())
                                .put("onSale", true);
                String categoryName = categoryNames.get(dish.getCategoryId());
                if (categoryName != null && !categoryName.isBlank()) {
                    item.put("categoryName", categoryName);
                }
                item.set("flavors", json.valueToTree(flavors.list(dish.getId())));
            }
            for (var meal :
                    allPages(page -> setmeals.listSetmeals(shop.getId(), false, page, 100))) {
                var item =
                        items.addObject()
                                .put("itemId", meal.getId())
                                .put("itemType", 2)
                                .put("categoryId", meal.getCategoryId())
                                .put("name", meal.getName())
                                .put("price", meal.getPrice())
                                .put("onSale", true);
                String categoryName = categoryNames.get(meal.getCategoryId());
                if (categoryName != null && !categoryName.isBlank()) {
                    item.put("categoryName", categoryName);
                }
                if (meal.getDescription() != null && !meal.getDescription().isBlank()) {
                    item.put("description", meal.getDescription());
                }
                if (meal.getDishes() != null && !meal.getDishes().isEmpty()) {
                    item.set("dishes", json.valueToTree(meal.getDishes()));
                }
            }
        }
        return result;
    }

    private static <T> List<T> allPages(IntFunction<PageResult<T>> fetch) {
        List<T> rows = new ArrayList<>();
        for (int page = 1; ; page++) {
            PageResult<T> result = fetch.apply(page);
            rows.addAll(result.getRecords());
            if (result.getRecords().isEmpty() || rows.size() >= result.getTotal()) {
                return rows;
            }
        }
    }
}
