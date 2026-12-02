package elm.coupon.constant;

/** 流水动作。每一次面额或状态变化都要落一条流水，这是对账与客诉的唯一依据 */
public final class CouponAction {

    public static final String GRANT = "GRANT";
    public static final String INFLATE = "INFLATE";
    public static final String USE = "USE";
    public static final String EXPIRE = "EXPIRE";
    /** 订单取消，券退回未使用（CR-9） */
    public static final String RELEASE = "RELEASE";

    private CouponAction() {
    }
}
