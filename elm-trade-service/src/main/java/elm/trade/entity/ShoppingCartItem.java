package elm.trade.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 购物车条目。对应 shopping_cart_items 表。
 *
 * <p>注意本表不存商品快照（名称/图片/单价）——那些在查询时实时取自 DishService / SetmealService，这样商家改价、下架能立刻反映到购物车。 快照只在下单那一刻落进
 * order_details。
 *
 * <p>DB 约束 chk_cart_items_target 强制 item_type 与 dish_id/setmeal_id 严格对应， chk_cart_items_quantity 要求
 * quantity > 0，所以数量减到 0 等于删除该行。
 */
@Data
@TableName("shopping_cart_items")
public class ShoppingCartItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private Long shopId;
    private Long dishId;
    private Long setmealId;

    /** 见 ItemType：1菜品，2套餐 */
    private Integer itemType;

    private String dishFlavor;
    private Integer quantity;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
