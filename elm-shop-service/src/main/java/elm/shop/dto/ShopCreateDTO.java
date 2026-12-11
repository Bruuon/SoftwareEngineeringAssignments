package elm.shop.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ShopCreateDTO {
    private String shopName;
    private String address;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private String phone;
}
