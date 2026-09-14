package elm.coupon.port;

/**
 * 红包模块需要知道的"顾客活跃情况"，由交易模块提供实现。
 *
 * 定义在 coupon 而不是 trade：trade 已经依赖 coupon（下单要用券），
 * 反过来让 coupon 依赖 trade 就成环了。coupon 只声明它要什么，谁来答由 Spring 装配。
 */
public interface CustomerActivityPort {

    /** 该顾客是否下过至少一单 */
    boolean hasOrders(Long userId);
}
