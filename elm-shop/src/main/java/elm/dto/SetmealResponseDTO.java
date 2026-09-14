package elm.dto;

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

    @Data
    public static class Item {

        private Long dishId;

        private String dishName;

        private BigDecimal dishPrice;

        private Integer copies;
    }
}
