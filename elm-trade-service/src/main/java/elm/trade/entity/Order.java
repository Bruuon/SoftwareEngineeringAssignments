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

/**
 * 订单。对应 orders 表。
 *
 * <p>order_no 是对外的订单号（唯一索引），与自增主键 id 分开： 主键给外键用，订单号给用户看，两者职责不同。
 *
 * <p>consignee / phone / region / addressDetail 是下单时的地址快照且 NOT NULL， 用户事后改地址簿不能影响历史订单。
 */
@Data
@TableName("orders")
public class Order implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;
    private Long userId;
    private Long shopId;
    private Long addressBookId;

    /** 见 OrderStatus */
    private Integer status;

    /** 商品总额 */
    private BigDecimal amount;

    /** 使用的红包券码，未用券为 null */
    private String couponCode;

    /** 红包优惠额，未用券为 0 */
    private BigDecimal discountAmount;

    /** 配送费快照，下单时从店铺配置定格 */
    private BigDecimal deliveryFee;

    /** 本单实际消耗的积分与折抵金额，分别存储以保留结算时的快照。 */
    private Integer pointCount;
    private BigDecimal pointDiscountAmount;

    /** 应付 = amount - discountAmount + deliveryFee - pointDiscountAmount */
    private BigDecimal payableAmount;

    public boolean usedPoints() {
        return pointCount != null && pointCount > 0;
    }

    private Integer paymentMethod;
    private LocalDateTime paidAt;
    private LocalDateTime dispatchedAt;
    private LocalDateTime completedAt;
    private LocalDateTime cancelledAt;
    private String cancelReason;
    private String remark;

    private String consignee;
    private String phone;
    private String region;
    private String addressDetail;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
