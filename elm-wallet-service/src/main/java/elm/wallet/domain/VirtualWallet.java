package elm.wallet.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class VirtualWallet {

    public BigDecimal recharge(BigDecimal amount, RechargeRewardPolicy policy) {
        throw new UnsupportedOperationException("TODO");
    }

    public Withdrawal withdraw(BigDecimal amount, WithdrawFeePolicy policy) {
        throw new UnsupportedOperationException("TODO");
    }

    public DebitAllocation debitForOrder(BigDecimal amount, LocalDateTime now) {
        throw new UnsupportedOperationException("TODO");
    }

    public void creditFrozen(BigDecimal amount) {
        throw new UnsupportedOperationException("TODO");
    }

    public void unfreezeToPrincipal(BigDecimal amount) {
        throw new UnsupportedOperationException("TODO");
    }

    public void refundToBuyer(DebitAllocation allocation) {
        throw new UnsupportedOperationException("TODO");
    }

    public void deductFrozenForRefund(BigDecimal amount) {
        throw new UnsupportedOperationException("TODO");
    }

    public void activateVip(BigDecimal limit) {
        throw new UnsupportedOperationException("TODO");
    }

    public void adjustOverdraftLimit(BigDecimal limit) {
        throw new UnsupportedOperationException("TODO");
    }

    public BigDecimal accrueInterestIfOverdue(LocalDate today, OverdraftPolicy policy) {
        throw new UnsupportedOperationException("TODO");
    }

    public void repayOverdraft(BigDecimal amount) {
        throw new UnsupportedOperationException("TODO");
    }

    public BigDecimal principalBalance() {
        throw new UnsupportedOperationException("TODO");
    }

    public BigDecimal bonusBalance() {
        throw new UnsupportedOperationException("TODO");
    }

    public BigDecimal frozenBalance() {
        throw new UnsupportedOperationException("TODO");
    }

    public BigDecimal usedOverdraft() {
        throw new UnsupportedOperationException("TODO");
    }

    public BigDecimal accruedInterest() {
        throw new UnsupportedOperationException("TODO");
    }

    public BigDecimal overdraftLimit() {
        throw new UnsupportedOperationException("TODO");
    }

    public LocalDateTime overdraftSince() {
        throw new UnsupportedOperationException("TODO");
    }

    public LocalDate lastInterestDate() {
        throw new UnsupportedOperationException("TODO");
    }
}
