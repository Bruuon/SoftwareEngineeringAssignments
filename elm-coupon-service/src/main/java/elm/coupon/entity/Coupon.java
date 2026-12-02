package elm.coupon.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 券实例。模板发给某个用户后的一张券。
 *
 * <p>code 是对外券码（随机、不可猜），自增 id 只在库内用。 version 是乐观锁：膨胀、核销这类"读-改-写"靠它保证并发下只成功一次。
 */
@Data
@TableName("coupons")
public class Coupon implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 对外券码，随机生成 */
    private String code;

    private Long templateId;

    private Long userId;

    /** 领取时的幂等键：同一请求重放返回同一张券 */
    private String requestId;

    /** 当前面额（分），膨胀会改它 */
    private Long faceValue;

    /** 见 CouponStatus */
    private Integer status;

    private LocalDateTime validFrom;

    private LocalDateTime validTo;

    /** 已膨胀次数 */
    private Integer inflateCount;

    /** 核销所属订单 */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Long orderId;

    @Version private Integer version;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
