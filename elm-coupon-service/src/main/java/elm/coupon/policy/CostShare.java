package elm.coupon.policy;

/** 一笔优惠的出资拆分（分）。platform + merchant 恒等于优惠额 */
public final class CostShare {

    private final long platform;

    private final long merchant;

    public CostShare(long platform, long merchant) {
        this.platform = platform;
        this.merchant = merchant;
    }

    public long getPlatform() {
        return platform;
    }

    public long getMerchant() {
        return merchant;
    }
}
