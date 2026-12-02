package elm.shop.dto;

import elm.shop.entity.Shop;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 顾客侧店铺列表项。只暴露顾客需要看的字段，不返回审核信息、拒绝原因等内部数据。
 */
@Data
public class ShopListItemDTO {
    private Long id;
    private String shopName;
    private String address;
    private String phone;
    private String description;
    private String logo;
    private Integer businessStatus; // 0休息中 1营业中 2临时闭店

    /** 起送价（元） */
    private BigDecimal minOrderAmount;

    /** 配送费（元） */
    private BigDecimal deliveryFee;

    public static ShopListItemDTO from(Shop shop) {
        ShopListItemDTO dto = new ShopListItemDTO();
        dto.setId(shop.getId());
        dto.setShopName(shop.getShopName());
        dto.setAddress(shop.getAddress());
        dto.setPhone(shop.getPhone());
        dto.setDescription(shop.getDescription());
        dto.setLogo(shop.getLogo());
        dto.setBusinessStatus(shop.getBusinessStatus());
        dto.setMinOrderAmount(shop.getMinOrderAmount());
        dto.setDeliveryFee(shop.getDeliveryFee());
        return dto;
    }
}
