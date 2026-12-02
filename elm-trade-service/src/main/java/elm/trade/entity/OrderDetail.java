package elm.trade.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 订单明细。对应 order_details 表。 商品名称、图片、单价全部是下单那一刻的快照，商家事后改价不影响历史订单。 */
@Data
@TableName("order_details")
public class OrderDetail implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long orderId;
    private Long dishId;
    private Long setmealId;

    /** 见 ItemType */
    private Integer itemType;

    private String itemName;
    private String itemImage;
    private String dishFlavor;

    /** 单价快照 */
    private BigDecimal unitPrice;

    private Integer quantity;

    /** 明细金额 = unitPrice × quantity */
    private BigDecimal amount;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
