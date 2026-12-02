package elm.wallet.domain;

import java.math.BigDecimal;

public record Withdrawal(BigDecimal netAmount, BigDecimal fee, BigDecimal bonusRecovered) {
}
