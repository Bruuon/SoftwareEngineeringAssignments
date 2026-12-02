package elm.wallet.domain;

import static elm.wallet.domain.WalletPolicyTest.CREDIT;
import static elm.wallet.domain.WalletPolicyTest.FEES;
import static elm.wallet.domain.WalletPolicyTest.REWARDS;
import static elm.wallet.domain.WalletPolicyTest.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDateTime;

class VirtualWalletTest {
    private static final LocalDateTime START = LocalDateTime.of(2026, 11, 1, 12, 0);
    private final VirtualWallet wallet = new VirtualWallet();

    @Test
    void rechargeSeparatesPrincipalAndBonus() {
        assertThat(wallet.recharge(money("1000"), REWARDS)).isEqualByComparingTo("100");
        wallet.recharge(money("40"), REWARDS);
        assertThat(wallet.principalBalance()).isEqualByComparingTo("1040");
        assertThat(wallet.bonusBalance()).isEqualByComparingTo("100");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void nonPositiveAmountsAreRejected(String amount) {
        assertThatThrownBy(() -> wallet.recharge(money(amount), REWARDS))
                .isInstanceOf(ParamException.class);
        assertThatThrownBy(() -> wallet.withdraw(money(amount), FEES))
                .isInstanceOf(ParamException.class);
        assertThatThrownBy(() -> wallet.debitForOrder(money(amount), START))
                .isInstanceOf(ParamException.class);
    }

    @Test
    void withdrawingPartThenRestRecoversAllBonus() {
        wallet.recharge(money("1000"), REWARDS);
        Withdrawal first = wallet.withdraw(money("250"), FEES);
        assertThat(first.netAmount()).isEqualByComparingTo("225");
        assertThat(first.fee()).isEqualByComparingTo("25");
        assertThat(first.bonusRecovered()).isEqualByComparingTo("25");
        assertThat(wallet.principalBalance()).isEqualByComparingTo("750");
        assertThat(wallet.bonusBalance()).isEqualByComparingTo("75");
        wallet.withdraw(money("750"), FEES);
        assertThat(wallet.bonusBalance()).isEqualByComparingTo("0");
        assertThat(wallet.principalBalance()).isEqualByComparingTo("0");
    }

    @Test
    void bonusCannotBeWithdrawnAsPrincipal() {
        wallet.recharge(money("100"), REWARDS);
        assertThatThrownBy(() -> wallet.withdraw(money("101"), FEES))
                .isInstanceOf(BusinessException.class);
        assertThat(wallet.principalBalance()).isEqualByComparingTo("100");
        assertThat(wallet.bonusBalance()).isEqualByComparingTo("5");
    }

    @Test
    void debitConsumesBonusThenPrincipal() {
        wallet.recharge(money("100"), REWARDS);
        DebitAllocation first = wallet.debitForOrder(money("3"), START);
        assertAllocation(first, "3", "0", "0");
        assertAllocation(wallet.debitForOrder(money("12"), START), "2", "10", "0");
        assertThat(wallet.principalBalance()).isEqualByComparingTo("90");
        assertThat(wallet.bonusBalance()).isEqualByComparingTo("0");
        assertThat(wallet.overdraftSince()).isNull();
    }

    @Test
    void insufficientFundsDoNotPartiallyDebit() {
        wallet.recharge(money("100"), REWARDS);
        assertThatThrownBy(() -> wallet.debitForOrder(money("106"), START))
                .isInstanceOf(BusinessException.class)
                .hasMessage("钱包可用余额不足");
        assertThat(wallet.principalBalance()).isEqualByComparingTo("100");
        assertThat(wallet.bonusBalance()).isEqualByComparingTo("5");
    }

    @Test
    void refundRestoresEachSourceAndClearsCreditStart() {
        wallet.activateVip(CREDIT.defaultLimit());
        wallet.recharge(money("100"), REWARDS);
        DebitAllocation paid = wallet.debitForOrder(money("115"), START);
        assertAllocation(paid, "5", "100", "10");
        assertThat(wallet.usedOverdraft()).isEqualByComparingTo("10");
        wallet.refundToBuyer(paid);
        assertThat(wallet.usedOverdraft()).isEqualByComparingTo("0");
        assertThat(wallet.overdraftSince()).isNull();
        assertThat(wallet.bonusBalance()).isEqualByComparingTo("5");
        assertThat(wallet.principalBalance()).isEqualByComparingTo("100");
    }

    @Test
    void refundAfterRepaymentReturnsAlreadyRepaidPartAsPrincipal() {
        borrow("100");
        wallet.repayOverdraft(money("60"));
        wallet.refundToBuyer(new DebitAllocation(money("0"), money("0"), money("100")));
        assertThat(wallet.usedOverdraft()).isEqualByComparingTo("0");
        assertThat(wallet.principalBalance()).isEqualByComparingTo("60");
    }

    @Test
    void outstandingDebtBlocksWithdrawalEvenAfterRecharge() {
        borrow("100");
        wallet.recharge(money("10"), REWARDS);
        assertThatThrownBy(() -> wallet.withdraw(money("5"), FEES))
                .isInstanceOf(BusinessException.class);
        assertThat(wallet.principalBalance()).isEqualByComparingTo("10");
    }

    @Test
    void repeatedBorrowingKeepsFirstDateAndChecksRemainingLimit() {
        borrow("400");
        wallet.debitForOrder(money("100"), START.plusDays(1));
        assertThat(wallet.overdraftSince()).isEqualTo(START);
        assertThatThrownBy(() -> wallet.debitForOrder(money("0.01"), START.plusDays(2)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("钱包可用余额不足");
        assertThat(wallet.usedOverdraft()).isEqualByComparingTo("500");
    }

    @Test
    void adjustedLimitCannotBeLessThanOutstandingDebt() {
        borrow("100");
        assertThatThrownBy(() -> wallet.adjustOverdraftLimit(money("99")))
                .isInstanceOf(BusinessException.class);
        wallet.adjustOverdraftLimit(money("100"));
        assertThat(wallet.overdraftLimit()).isEqualByComparingTo("100");
    }

    @Test
    void frozenReceiptsCanOnlyBeReleasedOrRefundedOnce() {
        wallet.creditFrozen(money("50"));
        assertThat(wallet.frozenBalance()).isEqualByComparingTo("50");
        assertThatThrownBy(() -> wallet.withdraw(money("1"), FEES))
                .isInstanceOf(BusinessException.class);
        wallet.unfreezeToPrincipal(money("30"));
        wallet.deductFrozenForRefund(money("20"));
        assertThat(wallet.frozenBalance()).isEqualByComparingTo("0");
        assertThat(wallet.principalBalance()).isEqualByComparingTo("30");
        assertThatThrownBy(() -> wallet.unfreezeToPrincipal(money("1")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> wallet.deductFrozenForRefund(money("1")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void interestStartsAfterGracePeriodAndOnlyChargesNewDays() {
        borrow("100");
        assertThat(interestOnDay(7)).isEqualByComparingTo("0");
        assertThat(interestOnDay(10)).isEqualByComparingTo("0.15");
        assertThat(interestOnDay(10)).isEqualByComparingTo("0");
        assertThat(interestOnDay(11)).isEqualByComparingTo("0.05");
        assertThat(wallet.accruedInterest()).isEqualByComparingTo("0.20");
        assertThat(wallet.lastInterestDate()).isEqualTo(START.toLocalDate().plusDays(11));
        assertThatThrownBy(() -> wallet.debitForOrder(money("1"), START.plusDays(11)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void repaymentPaysInterestBeforePrincipalAndResetsDates() {
        borrow("100");
        interestOnDay(10);
        wallet.repayOverdraft(money("0.10"));
        assertThat(wallet.accruedInterest()).isEqualByComparingTo("0.05");
        assertThat(wallet.usedOverdraft()).isEqualByComparingTo("100");
        wallet.repayOverdraft(money("50.05"));
        assertThat(wallet.usedOverdraft()).isEqualByComparingTo("50");
        assertThat(wallet.accruedInterest()).isEqualByComparingTo("0");
        wallet.repayOverdraft(money("50"));
        assertThat(wallet.usedOverdraft()).isEqualByComparingTo("0");
        assertThat(wallet.overdraftSince()).isNull();
        assertThat(wallet.lastInterestDate()).isNull();
    }

    private void borrow(String amount) {
        wallet.activateVip(CREDIT.defaultLimit());
        wallet.debitForOrder(money(amount), START);
    }

    private java.math.BigDecimal interestOnDay(int days) {
        return wallet.accrueInterestIfOverdue(START.toLocalDate().plusDays(days), CREDIT);
    }

    private static void assertAllocation(
            DebitAllocation allocation, String bonus, String principal, String overdraft) {
        assertThat(allocation.bonusUsed()).isEqualByComparingTo(bonus);
        assertThat(allocation.principalUsed()).isEqualByComparingTo(principal);
        assertThat(allocation.overdraftUsed()).isEqualByComparingTo(overdraft);
    }
}
