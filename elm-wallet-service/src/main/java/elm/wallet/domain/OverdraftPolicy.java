package elm.wallet.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record OverdraftPolicy(BigDecimal defaultLimit, int graceDays, BigDecimal dailyRate) {
    public BigDecimal interest(BigDecimal debt, long chargeableDays) {
        return debt.multiply(dailyRate)
                .multiply(BigDecimal.valueOf(chargeableDays))
                .setScale(2, RoundingMode.HALF_UP);
    }
}
