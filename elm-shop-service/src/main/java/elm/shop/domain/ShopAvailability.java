package elm.shop.domain;

import static elm.common.ShopStatus.*;
import static elm.shop.domain.CatalogStatus.*;

import elm.shop.entity.Shop;

import java.util.Objects;

public final class ShopAvailability {

    private ShopAvailability() {}

    public static String unavailableReason(Shop shop) {
        if (Objects.equals(shop.getBusinessStatus(), BUSINESS_SHUT_DOWN)) {
            return "该店铺已关店，不可下单";
        }
        if (Objects.equals(shop.getBusinessStatus(), BUSINESS_TEMP_CLOSED)) {
            return "该店铺临时闭店中，不可下单";
        }
        if (Objects.equals(shop.getBusinessStatus(), BUSINESS_RESTING)) {
            return "该店铺休息中，不可下单";
        }
        if (Objects.equals(shop.getPlatformStatus(), PLATFORM_DISABLED)) {
            return "该店铺已被平台停用";
        }
        if (!Objects.equals(shop.getAuditStatus(), AUDIT_APPROVED)) {
            return "该店铺审核未通过";
        }
        return null;
    }
}
