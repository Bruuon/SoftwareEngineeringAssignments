package elm.wallet.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record WithdrawFeePolicy(BigDecimal rate, BigDecimal minimumFee) {
    public BigDecimal fee(BigDecimal amount) {
        return amount.multiply(rate).max(minimumFee).min(amount).setScale(2, RoundingMode.HALF_UP);
    }
}
