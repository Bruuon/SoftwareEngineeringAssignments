package elm.coupon.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 券流水。发放、膨胀、核销、过期每一步一条，只增不改。
 * platformShare / merchantShare 现在全记平台出资，费用分摊（CR-1）来了只改写入处。
 */
@Data
@TableName("coupon_logs")
public class CouponLog implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long couponId;

    private String couponCode;

    private Long userId;

    /** 见 CouponAction */
    private String action;

    private Long amountBefore;

    private Long amountAfter;

    /** 本次动作平台承担的金额（分），仅 USE 有意义 */
    private Long platformShare;

    /** 本次动作商家承担的金额（分），仅 USE 有意义 */
    private Long merchantShare;

    /** 触发来源：REGISTER / CLAIM / ORDER:{id} 等 */
    private String source;

    /** 任务膨胀时完成的任务类型；随机膨胀与其他动作为 null */
    private String taskType;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
