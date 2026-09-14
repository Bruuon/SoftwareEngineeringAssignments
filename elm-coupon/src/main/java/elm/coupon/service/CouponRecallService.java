package elm.coupon.service;

/**
 * CR-6 过期召回：新人红包全部过期满 N 天、期间一单未下的顾客，补发一张回归红包。
 *
 * 每个顾客只召回一次（幂等键 RECALL:{userId}）。回归模板与宽限天数走配置。
 */
public interface CouponRecallService {

    /** 扫描并发放。@return 本次实际召回的人数 */
    int recallExpiredNewcomers();
}
