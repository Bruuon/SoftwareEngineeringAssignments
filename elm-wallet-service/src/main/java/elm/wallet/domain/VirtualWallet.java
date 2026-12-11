package elm.wallet.domain;

import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

public class VirtualWallet {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private BigDecimal principal = ZERO;
    private BigDecimal bonus = ZERO;
    private BigDecimal frozen = ZERO;
    private BigDecimal limit = ZERO;
    private BigDecimal debt = ZERO;
    private BigDecimal interest = ZERO;
    private LocalDateTime since;
    private LocalDate lastDate;

    public VirtualWallet() {}

    public VirtualWallet(
            BigDecimal principal,
            BigDecimal bonus,
            BigDecimal frozen,
            BigDecimal limit,
            BigDecimal debt,
            BigDecimal interest,
            LocalDateTime since,
            LocalDate lastDate) {
        this.principal = principal;
        this.bonus = bonus;
        this.frozen = frozen;
        this.limit = limit;
        this.debt = debt;
        this.interest = interest;
        this.since = since;
        this.lastDate = lastDate;
    }

    public BigDecimal recharge(BigDecimal amount, RechargeRewardPolicy policy) {
        BigDecimal deposit = positive(amount);
        BigDecimal reward = policy.reward(deposit);
        principal = principal.add(deposit);
        bonus = bonus.add(reward);
        return reward;
    }

    public Withdrawal withdraw(BigDecimal amount, WithdrawFeePolicy policy) {
        BigDecimal requested = positive(amount);
        if (debt.signum() > 0 || interest.signum() > 0) {
            throw new BusinessException("请先还清透支和利息");
        }
        if (requested.compareTo(principal) > 0) {
            throw new BusinessException("可提现本金不足");
        }
        BigDecimal recovered = bonus.multiply(requested).divide(principal, 2, RoundingMode.HALF_UP);
        BigDecimal fee = policy.fee(requested);
        principal = principal.subtract(requested);
        bonus = bonus.subtract(recovered);
        return new Withdrawal(requested.subtract(fee), fee, recovered);
    }

    /** 赠金不能用于提现，因此订单消费优先使用赠金。 */
    public DebitAllocation debitForOrder(BigDecimal amount, LocalDateTime now) {
        BigDecimal requested = positive(amount);
        BigDecimal fromBonus = bonus.min(requested);
        BigDecimal remaining = requested.subtract(fromBonus);
        BigDecimal fromPrincipal = principal.min(remaining);
        BigDecimal credit = remaining.subtract(fromPrincipal);
        if (credit.signum() > 0) {
            if (interest.signum() > 0 || credit.compareTo(limit.subtract(debt)) > 0) {
                throw new BusinessException("钱包可用余额不足");
            }
            if (debt.signum() == 0) {
                since = now;
            }
            debt = debt.add(credit);
        }
        principal = principal.subtract(fromPrincipal);
        bonus = bonus.subtract(fromBonus);
        return new DebitAllocation(fromBonus, fromPrincipal, credit);
    }

    public void creditFrozen(BigDecimal amount) {
        frozen = frozen.add(positive(amount));
    }

    public void unfreezeToPrincipal(BigDecimal amount) {
        BigDecimal released = positive(amount);
        deductFrozenForRefund(released);
        principal = principal.add(released);
    }

    public void deductFrozenForRefund(BigDecimal amount) {
        BigDecimal requested = positive(amount);
        if (requested.compareTo(frozen) > 0) {
            throw new BusinessException("冻结余额不足");
        }
        frozen = frozen.subtract(requested);
    }

    public void reverseSettledSale(BigDecimal amount) {
        principal = principal.subtract(positive(amount));
    }

    public void refundToBuyer(DebitAllocation allocation) {
        BigDecimal credit = allocation.overdraftUsed().min(debt);
        debt = debt.subtract(credit);
        principal =
                principal
                        .add(allocation.principalUsed())
                        .add(allocation.overdraftUsed().subtract(credit));
        bonus = bonus.add(allocation.bonusUsed());
        clearDatesIfRepaid();
    }

    public void activateVip(BigDecimal defaultLimit) {
        adjustOverdraftLimit(defaultLimit);
    }

    public void adjustOverdraftLimit(BigDecimal newLimit) {
        if (newLimit == null || newLimit.signum() < 0) {
            throw new ParamException("透支额度不能为负");
        }
        BigDecimal rounded = newLimit.setScale(2, RoundingMode.HALF_UP);
        if (rounded.compareTo(debt) < 0) {
            throw new BusinessException("额度不能低于已用透支本金");
        }
        limit = rounded;
    }

    public BigDecimal accrueInterestIfOverdue(LocalDate today, OverdraftPolicy policy) {
        if (debt.signum() == 0) {
            return ZERO;
        }
        LocalDate from =
                lastDate == null ? since.toLocalDate().plusDays(policy.graceDays()) : lastDate;
        long days = ChronoUnit.DAYS.between(from, today);
        if (days <= 0) {
            return ZERO;
        }
        BigDecimal charge = policy.interest(debt, days);
        interest = interest.add(charge);
        lastDate = today;
        return charge;
    }

    public void repayOverdraft(BigDecimal amount) {
        BigDecimal payment = positive(amount);
        if (payment.compareTo(interest.add(debt)) > 0) {
            throw new BusinessException("还款金额超过欠款");
        }
        BigDecimal interestPaid = payment.min(interest);
        interest = interest.subtract(interestPaid);
        debt = debt.subtract(payment.subtract(interestPaid));
        clearDatesIfRepaid();
    }

    private void clearDatesIfRepaid() {
        if (debt.signum() == 0 && interest.signum() == 0) {
            since = null;
            lastDate = null;
        }
    }

    private static BigDecimal positive(BigDecimal value) {
        if (value == null || value.setScale(2, RoundingMode.HALF_UP).signum() <= 0) {
            throw new ParamException("金额须大于零");
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal principalBalance() {
        return principal;
    }

    public BigDecimal bonusBalance() {
        return bonus;
    }

    public BigDecimal frozenBalance() {
        return frozen;
    }

    public BigDecimal overdraftLimit() {
        return limit;
    }

    public BigDecimal usedOverdraft() {
        return debt;
    }

    public BigDecimal accruedInterest() {
        return interest;
    }

    public LocalDateTime overdraftSince() {
        return since;
    }

    public LocalDate lastInterestDate() {
        return lastDate;
    }
}
