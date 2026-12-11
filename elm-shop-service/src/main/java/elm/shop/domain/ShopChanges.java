package elm.shop.domain;

import static elm.common.ShopStatus.*;
import static elm.shop.domain.CatalogStatus.*;

import elm.common.exception.ParamException;
import elm.shop.dto.ShopUpdateDTO;
import elm.shop.entity.Shop;

import java.math.RoundingMode;

public final class ShopChanges {
    private ShopChanges() {}

    public static void validatePhone(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            return;
        }
        String trimmed = phone.trim();
        if (!trimmed.matches("^1[3-9]\\d{9}$")) {
            throw new ParamException("联系电话格式不正确，应为 11 位手机号");
        }
    }

    public static boolean applyDirectChanges(
            Shop shop,
            ShopUpdateDTO dto,
            boolean approved,
            String newName,
            String newAddress,
            ShopLocation newLocation) {
        boolean direct = false;
        if (!approved && newName != null) {
            shop.setShopName(newName);
            direct = true;
        }
        if (!approved && newAddress != null) {
            shop.setAddress(newAddress);
            direct = true;
        }
        if (!approved && newLocation != null) {
            newLocation.applyTo(shop);
            direct = true;
        }
        if (dto.getPhone() != null && !dto.getPhone().trim().isEmpty()) {
            shop.setPhone(dto.getPhone().trim());
            direct = true;
        }
        if (dto.getMinOrderAmount() != null) {
            shop.setMinOrderAmount(dto.getMinOrderAmount().setScale(2, RoundingMode.HALF_UP));
            direct = true;
        }
        if (dto.getDeliveryFee() != null) {
            shop.setDeliveryFee(dto.getDeliveryFee().setScale(2, RoundingMode.HALF_UP));
            direct = true;
        }
        // 已拒绝的店铺任何修改都视为重新提交
        if (shop.getAuditStatus() != null && shop.getAuditStatus() == APPROVAL_REJECTED) {
            shop.setAuditStatus(APPROVAL_PENDING);
            shop.setBusinessStatus(BUSINESS_RESTING);
            shop.setRejectReason(null);
            direct = true;
        }
        return direct;
    }

    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
