package elm.shop.dto;

import elm.shop.entity.Dish;
import elm.shop.entity.Setmeal;
import elm.shop.entity.SetmealDish;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 套餐详情：本体 + 包含的菜品（带菜名与单价，前端不用再查） */
@Data
public class SetmealResponseDTO {

    private Long id;

    private Long shopId;

    private Long categoryId;

    private String name;

    private BigDecimal price;

    private String image;

    private String description;

    private Integer status;

    private List<Item> dishes;

    public static SetmealResponseDTO from(Setmeal setmeal, List<Item> items) {
        SetmealResponseDTO dto = new SetmealResponseDTO();
        dto.setId(setmeal.getId());
        dto.setShopId(setmeal.getShopId());
        dto.setCategoryId(setmeal.getCategoryId());
        dto.setName(setmeal.getName());
        dto.setPrice(setmeal.getPrice());
        dto.setImage(setmeal.getImage());
        dto.setDescription(setmeal.getDescription());
        dto.setStatus(setmeal.getStatus());
        dto.setDishes(items);
        return dto;
    }

    @Data
    public static class Item {

        private Long dishId;

        private String dishName;

        private BigDecimal dishPrice;

        private Integer copies;

        public static Item from(SetmealDish relation, Dish dish) {
            Item item = new Item();
            item.setDishId(relation.getDishId());
            item.setCopies(relation.getCopies());
            if (dish != null) {
                item.setDishName(dish.getName());
                item.setDishPrice(dish.getPrice());
            }
            return item;
        }
    }
}
