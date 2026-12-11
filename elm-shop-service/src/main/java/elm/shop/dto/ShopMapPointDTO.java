package elm.shop.dto;

import elm.shop.entity.Shop;

import java.math.BigDecimal;

/** 顾客地图用于展示图钉及打开店铺详情的字段。 */
public record ShopMapPointDTO(
        Long id,
        String shopName,
        String address,
        Integer businessStatus,
        BigDecimal longitude,
        BigDecimal latitude) {

    public static ShopMapPointDTO from(Shop shop) {
        return new ShopMapPointDTO(
                shop.getId(),
                shop.getShopName(),
                shop.getAddress(),
                shop.getBusinessStatus(),
                shop.getLongitude(),
                shop.getLatitude());
    }
}
