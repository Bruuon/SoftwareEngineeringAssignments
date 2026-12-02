package elm.wallet.dto;

import elm.wallet.entity.WalletTransaction;

import java.math.BigDecimal;

public record FundsReceipt(
        String txNo,
        BigDecimal amount,
        BigDecimal feeAmount,
        BigDecimal bonusDelta,
        BigDecimal netAmount) {
    public static FundsReceipt from(WalletTransaction tx) {
        return new FundsReceipt(
                tx.getTxNo(),
                tx.getAmount(),
                tx.getFeeAmount(),
                tx.getBonusDelta(),
                tx.getAmount().subtract(tx.getFeeAmount()));
    }
}
