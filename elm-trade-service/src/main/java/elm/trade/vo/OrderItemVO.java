package elm.trade.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 订单明细项。全部是下单时的快照，不随商品后续变更而变化。 */
@Data
public class OrderItemVO {

    private Long id;

    /** 见 ItemType */
    private Integer itemType;

    private Long dishId;

    private Long setmealId;

    private String itemName;

    private String itemImage;

    private String dishFlavor;

    private BigDecimal unitPrice;

    private Integer quantity;

    private BigDecimal amount;
}
