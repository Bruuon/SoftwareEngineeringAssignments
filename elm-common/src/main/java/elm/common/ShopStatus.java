package elm.common;

/**
 * 店铺状态取值常量。
 *
 * 「能否下单」的判定规则不在这里——那是 ShopService.assertShopAvailable /
 * isAvailable 的职责，全平台唯一入口。本类只提供状态字面量，避免各处写魔数。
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
}
