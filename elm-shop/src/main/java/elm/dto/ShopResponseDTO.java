package elm.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ShopResponseDTO {
    private Long id;
    private Long merchantId;
    private String shopName;
    private String address;
    private String phone;
    private Integer auditStatus;
    private Integer businessStatus;
    private Integer platformStatus;

    /** 起送价（元） */
    private BigDecimal minOrderAmount;

    /** 配送费（元） */
    private BigDecimal deliveryFee;
}
