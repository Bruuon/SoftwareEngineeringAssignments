package elm.wallet.domain;

import java.math.BigDecimal;

public record WithdrawFeePolicy(BigDecimal rate, BigDecimal minimumFee) {
    public BigDecimal fee(BigDecimal amount) {
        throw new UnsupportedOperationException("TODO");
    }
}
