package elm.coupon.policy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * CR-1 费用分摊：优惠 ≤ 5 元商家全担；> 5 元商家担 5 元、其余平台担。
 * 纯函数，直接 new 出来测。金额为分。
 */
@DisplayName("出资分摊规则 CostSharePolicy")
class CostSharePolicyTest {

    private final CostSharePolicy policy = new CappedMerchantSharePolicy(new BigDecimal("5"));

    @Test
    @DisplayName("优惠低于封顶：商家全担，平台 0")
    void split_merchantPaysAllBelowCap() {
        CostShare share = policy.split(300);
        assertEquals(300, share.getMerchant());
        assertEquals(0, share.getPlatform());
    }

    @Test
    @DisplayName("优惠恰好等于封顶：商家全担")
    void split_merchantPaysAllAtCap() {
        CostShare share = policy.split(500);
        assertEquals(500, share.getMerchant());
        assertEquals(0, share.getPlatform());
    }

    @Test
    @DisplayName("优惠超过封顶：商家担封顶额，超出部分平台担")
    void split_capsMerchantAboveCap() {
        CostShare share = policy.split(1200);
        assertEquals(500, share.getMerchant());
        assertEquals(700, share.getPlatform());
    }

    @Test
    @DisplayName("两方之和恒等于优惠额，一分不多不少")
    void split_sumsToDiscount() {
        for (long discount : new long[]{0, 1, 499, 500, 501, 1200, 99999}) {
            CostShare share = policy.split(discount);
            assertEquals(discount, share.getPlatform() + share.getMerchant(), "discount=" + discount);
        }
    }

    @Test
    @DisplayName("封顶配成 0 即退回平台全额出资")
    void split_zeroCapMeansPlatformOnly() {
        CostShare share = new CappedMerchantSharePolicy(BigDecimal.ZERO).split(1200);
        assertEquals(1200, share.getPlatform());
        assertEquals(0, share.getMerchant());
    }
}
