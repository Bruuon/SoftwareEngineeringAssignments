package elm.shop.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ShopAuditListItemDTO {

    private Long id;

    private Long shopId;

    private String shopName; // 店铺当前名称（旧）

    private String newShopName; // 商家申请的新名称

    private String oldAddress; // 旧地址
    private String newAddress; // 新地址

    private BigDecimal oldLongitude;
    private BigDecimal oldLatitude;
    private BigDecimal newLongitude;
    private BigDecimal newLatitude;

    private String oldPhone; // 旧电话
    private String newPhone; // 新电话

    private Integer status; // 0-待审核 1-通过 2-拒绝

    private String reason; // 拒绝原因

    private LocalDateTime createdAt;
}
