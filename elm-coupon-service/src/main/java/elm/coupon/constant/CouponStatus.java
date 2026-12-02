package elm.coupon.constant;

/**
 * 券实例状态。v1 下单即核销，不进入 LOCKED；枚举值先留着，支付上线时补那条边。
 */
public final class CouponStatus {

    public static final int UNUSED = 1;
    public static final int LOCKED = 2;
    public static final int USED = 3;
    public static final int EXPIRED = 4;

    private CouponStatus() {
    }
}
