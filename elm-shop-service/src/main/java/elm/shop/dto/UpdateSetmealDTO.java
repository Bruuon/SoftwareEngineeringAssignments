package elm.shop.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 修改套餐。字段为 null 表示不改；dishes 非 null 时整体替换 */
@Data
public class UpdateSetmealDTO {

    private Long categoryId;

    private String name;

    private BigDecimal price;

    private String image;

    private String description;

    /** 0 下架，1 上架 */
    private Integer status;

    private List<SetmealDishDTO> dishes;
}
