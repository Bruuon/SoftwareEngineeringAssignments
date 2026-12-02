package elm.shop.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 新建套餐。分类必须是本店的套餐分类，菜品必须是本店的 */
@Data
public class CreateSetmealDTO {

    private Long categoryId;

    private String name;

    private BigDecimal price;

    private String image;

    private String description;

    private List<SetmealDishDTO> dishes;
}
