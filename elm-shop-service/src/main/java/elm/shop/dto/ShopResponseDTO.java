package elm.shop.dto;

import elm.shop.entity.Shop;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ShopResponseDTO {
    private Long id;
    private Long merchantId;
    private String shopName;
    private String address;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private String phone;
    private Integer auditStatus;
    private Integer businessStatus;
    private Integer platformStatus;

    /** 起送价（元） */
    private BigDecimal minOrderAmount;

    /** 配送费（元） */
    private BigDecimal deliveryFee;

    public static ShopResponseDTO from(Shop shop) {
        ShopResponseDTO dto = new ShopResponseDTO();
        dto.setId(shop.getId());
        dto.setMerchantId(shop.getMerchantId());
        dto.setShopName(shop.getShopName());
        dto.setAddress(shop.getAddress());
        dto.setLongitude(shop.getLongitude());
        dto.setLatitude(shop.getLatitude());
        dto.setPhone(shop.getPhone());
        dto.setAuditStatus(shop.getAuditStatus());
        dto.setBusinessStatus(shop.getBusinessStatus());
        dto.setPlatformStatus(shop.getPlatformStatus());
        dto.setMinOrderAmount(shop.getMinOrderAmount());
        dto.setDeliveryFee(shop.getDeliveryFee());
        return dto;
    }
}
