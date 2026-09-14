package elm.coupon.policy;

/**
 * 出资方规则：一笔优惠由平台和商家各承担多少。
 *
 * CR-1 之前平台全额出资；之后按阈值分摊。规则独立成策略，核销代码只管调用，
 * 以后改成按比例、按商家等级分摊都只换实现。
 */
public interface CostSharePolicy {

    /** @param discount 本次优惠额（分），≥ 0 */
    CostShare split(long discount);
}
