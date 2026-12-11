package elm.shop.domain;

import elm.common.exception.ParamException;
import elm.shop.entity.Shop;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** 高德 GCJ-02 坐标，按数据库精度比较和保存。 */
public record ShopLocation(BigDecimal longitude, BigDecimal latitude) {

    public static ShopLocation from(BigDecimal longitude, BigDecimal latitude, boolean required) {
        if (!required && longitude == null && latitude == null) {
            return null;
        }
        if (longitude == null || latitude == null) {
            throw new ParamException("请在高德地图上确认店铺位置");
        }
        return new ShopLocation(
                coordinate(longitude, 180, "经度"), coordinate(latitude, 90, "纬度"));
    }

    public boolean matches(Shop shop) {
        return shop.getLongitude() != null
                && shop.getLatitude() != null
                && longitude.compareTo(shop.getLongitude()) == 0
                && latitude.compareTo(shop.getLatitude()) == 0;
    }

    public void applyTo(Shop shop) {
        shop.setLongitude(longitude);
        shop.setLatitude(latitude);
    }

    private static BigDecimal coordinate(BigDecimal value, int max, String label) {
        if (value.abs().compareTo(BigDecimal.valueOf(max)) > 0) {
            throw new ParamException(label + "超出范围");
        }
        return value.setScale(6, RoundingMode.HALF_UP);
    }
}
