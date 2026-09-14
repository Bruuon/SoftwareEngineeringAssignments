package elm.coupon.model;

/**
 * 一张券对一个订单快照的评估结果：能用则给出优惠额（分），不能用则给出原因。
 * 原因是要展示给用户的（"还差 8 元可用"），不是给开发看的。
 */
public final class Evaluation {

    /** 优惠作用于哪一项金额。CR-2 之前只有商品金额 */
    public enum Target {
        ITEMS, DELIVERY
    }

    private final boolean usable;

    private final long discount;

    private final String reason;

    private final Target target;

    private Evaluation(boolean usable, long discount, String reason, Target target) {
        this.usable = usable;
        this.discount = discount;
        this.reason = reason;
        this.target = target;
    }

    /** 作用于商品金额 */
    public static Evaluation usable(long discount) {
        return new Evaluation(true, discount, null, Target.ITEMS);
    }

    /** 作用于配送费 */
    public static Evaluation usableOnDelivery(long discount) {
        return new Evaluation(true, discount, null, Target.DELIVERY);
    }

    public static Evaluation unusable(String reason) {
        return new Evaluation(false, 0L, reason, Target.ITEMS);
    }

    public Target getTarget() {
        return target;
    }

    public boolean isUsable() {
        return usable;
    }

    public long getDiscount() {
        return discount;
    }

    public String getReason() {
        return reason;
    }
}
