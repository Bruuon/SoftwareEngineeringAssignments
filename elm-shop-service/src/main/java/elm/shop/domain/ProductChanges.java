package elm.shop.domain;

import static elm.shop.domain.CatalogStatus.ACTIVE;
import static elm.shop.domain.CatalogStatus.OFF_SALE;

import elm.shop.dto.CreateProductDTO;
import elm.shop.dto.UpdateProductDTO;
import elm.shop.entity.Dish;

import java.math.RoundingMode;

/** 把已经校验的商品信息写入菜品，保留修改请求未提供的字段。 */
public final class ProductChanges {
    private ProductChanges() {}

    public static Dish create(Long shopId, CreateProductDTO dto) {
        Dish dish = new Dish();
        dish.setShopId(shopId);
        dish.setCategoryId(dto.getCategoryId());
        dish.setName(dto.getName().trim());
        dish.setPrice(dto.getPrice().setScale(2, RoundingMode.HALF_UP));
        dish.setStock(dto.getStock() == null ? 0 : dto.getStock());
        dish.setImage(dto.getImage());
        dish.setDescription(dto.getDescription());
        dish.setStatus(dto.getStatus() == null ? OFF_SALE : dto.getStatus());
        dish.setDeleted(ACTIVE);
        return dish;
    }

    public static void apply(Dish dish, UpdateProductDTO dto) {
        if (dto.getName() != null) {
            dish.setName(dto.getName().trim());
        }

        if (dto.getPrice() != null) {
            dish.setPrice(dto.getPrice().setScale(2, RoundingMode.HALF_UP));
        }

        if (dto.getStock() != null) {
            dish.setStock(dto.getStock());
        }

        if (dto.getImage() != null) {
            dish.setImage(dto.getImage());
        }

        if (dto.getDescription() != null) {
            dish.setDescription(dto.getDescription());
        }

        if (dto.getStatus() != null) {
            dish.setStatus(dto.getStatus());
        }
    }
}
