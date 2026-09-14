package elm.coupon.policy;

import elm.coupon.support.Money;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * 商家封顶分摊：优惠 ≤ 封顶额时商家全担；超出部分由平台承担。
 * 封顶额可配置，配成 0 就退回"平台全额出资"。
 */
@Component
public class CappedMerchantSharePolicy implements CostSharePolicy {

    private final long merchantCap;

    public CappedMerchantSharePolicy(@Value("${elm.coupon.cost-share.merchant-cap-yuan:5}") BigDecimal merchantCapYuan) {
        this.merchantCap = Money.toCents(merchantCapYuan);
    }

    @Override
    public CostShare split(long discount) {
        long merchant = Math.min(Math.max(discount, 0L), merchantCap);
        return new CostShare(discount - merchant, merchant);
    }
}
