package elm.common;

/**
 * 订单状态。对应 orders.status，取值范围与 chk_orders_status 一致。
 *
 * 阶段一不接支付、不做取消，下单后直接进入 PENDING_DISPATCH；
 * PENDING_PAYMENT / CANCELLED 是给第二周需求变更预留的，值域先对齐，避免届时改表。
 */
public final class OrderStatus {

    /** 待付款 */
    public static final int PENDING_PAYMENT = 1;

    /** 待派送 */
    public static final int PENDING_DISPATCH = 2;

    /** 已派送 */
    public static final int DISPATCHED = 3;

    /** 已完成 */
    public static final int COMPLETED = 4;

    /** 已取消 */
    public static final int CANCELLED = 5;

    public static final int MIN = PENDING_PAYMENT;

    public static final int MAX = CANCELLED;

    private OrderStatus() {
    }

    /** 校验查询过滤用的状态值是否合法 */
    public static boolean isValid(Integer status) {
        return status != null && status >= MIN && status <= MAX;
    }
}
