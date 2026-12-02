package elm.wallet.domain;

import java.math.BigDecimal;

public record DebitAllocation(
        BigDecimal bonusUsed, BigDecimal principalUsed, BigDecimal overdraftUsed) {}
