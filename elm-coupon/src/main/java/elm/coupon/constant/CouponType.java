package elm.coupon.constant;

/**
 * 红包类型。新增类型时在此加常量并补一个 CouponRule 实现，不改其他类型的代码。
 */
public final class CouponType {

    /** 无门槛：直接减面额 */
    public static final int NO_THRESHOLD = 1;

    /** 满减：达到门槛减面额 */
    public static final int FULL_REDUCTION = 2;

    /** 折扣：达到门槛打折，必须有封顶 */
    public static final int DISCOUNT = 3;

    /** 品类：限指定分类，规则同满减 */
    public static final int CATEGORY = 4;

    /** 免配送费（CR-2）：优惠作用于配送费而不是商品金额。面额 0 表示全免 */
    public static final int FREE_DELIVERY = 5;

    private CouponType() {
    }

    public static boolean isValid(Integer type) {
        return type != null && type >= NO_THRESHOLD && type <= FREE_DELIVERY;
    }
}
