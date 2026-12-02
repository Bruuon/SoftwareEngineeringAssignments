package elm.wallet.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

public record RechargeRewardPolicy(Map<BigDecimal, BigDecimal> tiers) {
    public BigDecimal reward(BigDecimal amount) {
        return tiers.entrySet().stream()
                .filter(tier -> amount.compareTo(tier.getKey()) >= 0)
                .max(Map.Entry.comparingByKey())
                .map(Map.Entry::getValue)
                .orElse(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
