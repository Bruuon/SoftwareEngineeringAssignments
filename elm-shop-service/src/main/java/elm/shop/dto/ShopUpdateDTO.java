package elm.shop.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ShopUpdateDTO {
    private String shopName;
    private String address;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private String phone;

    /** 起送价（元） */
    private BigDecimal minOrderAmount;

    /** 配送费（元） */
    private BigDecimal deliveryFee;
}
