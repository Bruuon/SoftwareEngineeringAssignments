package elm.shop.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("shops")
public class Shop implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long merchantId;
    private String shopName;
    private String address;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private String phone;
    private String description;
    private String logo;

    /** 起送价：商品总额低于此不可下单 */
    private BigDecimal minOrderAmount;

    private BigDecimal deliveryFee;
    private Integer auditStatus;
    private Integer businessStatus;
    private Integer platformStatus;

    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.IGNORED)
    private String rejectReason;

    private Long reviewedBy;
    private LocalDateTime reviewedAt;
    private LocalDateTime closedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
