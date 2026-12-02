package elm.wallet.domain;

import java.math.BigDecimal;
import java.util.Map;

public record RechargeRewardPolicy(Map<BigDecimal, BigDecimal> tiers) {
    public BigDecimal reward(BigDecimal amount) {
        throw new UnsupportedOperationException("TODO");
    }
}
