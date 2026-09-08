package elm.common;

import elm.entity.Shop;

/**
 * 店铺状态。一家店能不能被下单，要三个状态同时满足，
 * 判断逻辑只写在这里一处，购物车与订单共用。
 */
public final class ShopStatus {

    /** audit_status：0待审核，1审核通过，2审核拒绝 */
    public static final int AUDIT_APPROVED = 1;

    /** business_status：0休息中，1营业中，2临时闭店，3已关店 */
    public static final int BUSINESS_RESTING = 0;
    public static final int BUSINESS_OPEN = 1;
    public static final int BUSINESS_TEMP_CLOSED = 2;
    public static final int BUSINESS_SHUT_DOWN = 3;

    /** platform_status：0平台停用，1平台启用 */
    public static final int PLATFORM_ENABLED = 1;

    private ShopStatus() {
    }

    /**
     * 该店铺当前是否可加购、可下单。
     * 审核未通过、平台停用、非营业中（休息/临时闭店/已关店）任意一条都不行。
     */
    public static boolean isOrderable(Shop shop) {
        return shop != null
                && Integer.valueOf(AUDIT_APPROVED).equals(shop.getAuditStatus())
                && Integer.valueOf(PLATFORM_ENABLED).equals(shop.getPlatformStatus())
                && Integer.valueOf(BUSINESS_OPEN).equals(shop.getBusinessStatus());
    }
}
