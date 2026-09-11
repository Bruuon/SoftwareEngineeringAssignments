package elm.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 购物车单个条目的展示对象。
 * 名称、图片、单价不存在购物车表里，查询时实时取自商品，
 * 所以商家改价、下架能立刻反映到用户购物车。
 */
@Data
public class CartItemVO {

    private Long id;

    /** 见 ItemType */
    private Integer itemType;

    /** 菜品 id，对外与请求体一致用 productId */
    private Long productId;

    private Long setmealId;

    private String itemName;

    private String itemImage;

    private String dishFlavor;

    /** 实时单价 */
    private BigDecimal unitPrice;

    private Integer quantity;

    /** 小计 = unitPrice × quantity */
    private BigDecimal amount;

    /** 该条目当前能否下单（下架、已删除、库存不足时为 false） */
    private Boolean available;

    /** 不可下单的原因，available 为 true 时为 null */
    private String unavailableReason;
}
