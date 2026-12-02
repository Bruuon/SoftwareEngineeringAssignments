package elm.wallet.domain;

import java.math.BigDecimal;

public record OverdraftPolicy(BigDecimal defaultLimit, int graceDays, BigDecimal dailyRate) {
    public BigDecimal interest(BigDecimal debt, long chargeableDays) {
        throw new UnsupportedOperationException("TODO");
    }
}
