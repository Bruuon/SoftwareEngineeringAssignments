package elm.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 店铺。对应 shops 表。
 *
 * 归属 M2 店铺模块，由 M5/M6 先行按 schema.sql 生成以解除编译依赖，
 * M2 负责人接手后可增补字段，改动请同步 M5/M6。
 */
@Data
@TableName("shops")
public class Shop implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long merchantId;
    private String shopName;
    private String address;
    private String phone;
    private String description;
    private String logo;
    private Integer auditStatus;
    private Integer businessStatus;
    private Integer platformStatus;
    private String rejectReason;
    private Long reviewedBy;
    private LocalDateTime reviewedAt;
    private LocalDateTime closedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
