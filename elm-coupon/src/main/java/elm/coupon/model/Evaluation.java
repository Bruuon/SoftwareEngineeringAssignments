package elm.coupon.model;

/**
 * 一张券对一个订单快照的评估结果：能用则给出优惠额（分），不能用则给出原因。
 * 原因是要展示给用户的（"还差 8 元可用"），不是给开发看的。
 */
public final class Evaluation {

    private final boolean usable;

    private final long discount;

    private final String reason;

    private Evaluation(boolean usable, long discount, String reason) {
        this.usable = usable;
        this.discount = discount;
        this.reason = reason;
    }

    public static Evaluation usable(long discount) {
        return new Evaluation(true, discount, null);
    }

    public static Evaluation unusable(String reason) {
        return new Evaluation(false, 0L, reason);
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
