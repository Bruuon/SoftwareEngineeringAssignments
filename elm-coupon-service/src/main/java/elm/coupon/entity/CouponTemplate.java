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
 * 红包模板。运营配置的一份规则，本身不属于任何用户。
 *
 * 所有金额字段单位为「分」（long），模块内不出现浮点与 BigDecimal，
 * 只在对外 DTO/VO 的边界处转换为元。
 */
@Data
@TableName("coupon_templates")
public class CouponTemplate implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    /** 见 CouponType */
    private Integer type;

    /** 面额（分）。折扣券此字段无意义，置 0 */
    private Long faceValue;

    /** 门槛（分），0 为无门槛 */
    private Long threshold;

    /** 折扣率，百分制：80 = 8 折。仅折扣券使用 */
    private Integer discountRate;

    /** 折扣封顶（分）。折扣券必填 */
    private Long maxDiscount;

    /** 适用分类。仅品类券使用 */
    private Long categoryId;

    /** 适用店铺。null 为全平台 */
    private Long shopId;

    /** 见 ValidMode */
    private Integer validMode;

    private LocalDateTime validFrom;

    private LocalDateTime validTo;

    /** 领取后有效小时数。仅 RELATIVE 模式使用 */
    private Integer validHours;

    private Integer totalStock;

    private Integer remainingStock;

    private Integer perUserLimit;

    /** 见 TemplateStatus */
    private Integer status;

    private Boolean inflatable;

    /** 膨胀上限（分） */
    private Long inflateMax;

    /** 单次膨胀随机区间下限（分），同时也是保底增幅 */
    private Long inflateMinStep;

    /** 单次膨胀随机区间上限（分） */
    private Long inflateMaxStep;

    /** 单券可膨胀次数 */
    private Integer inflateTimes;

    /** 膨胀后剩余有效小时数 */
    private Integer inflateValidHours;

    /** 见 InflateMode，默认随机 */
    private Integer inflateMode;

    /** 任务模式各任务的固定增幅（分），JSON 字符串：{"BROWSE_SHOPS":200,"SHARE":300} */
    private String inflateTaskRules;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
