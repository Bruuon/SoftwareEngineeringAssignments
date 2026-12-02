package elm.account.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/** 顾客收货地址。对应 address_books 表。下单时把这四个字段快照进 orders。 */
@Data
@TableName("address_books")
public class AddressBook implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private String consignee;
    private String phone;
    private String region;
    private String addressDetail;
    private String label;

    /** 0否，1是。每个用户至多一条默认地址 */
    @TableField("is_default")
    @JsonProperty("isDefault")
    private Integer defaultAddress;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
