package elm.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import elm.wallet.domain.RechargeRewardPolicy;
import elm.wallet.domain.WithdrawFeePolicy;
import elm.wallet.entity.WalletAccount;
import elm.wallet.entity.WalletTransaction;
import elm.wallet.mapper.WalletAccountMapper;
import elm.wallet.mapper.WalletTransactionMapper;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Map;

class VirtualWalletServiceImplTest {
    private final WalletAccountMapper accounts = mock(WalletAccountMapper.class);
    private final WalletTransactionMapper ledger = mock(WalletTransactionMapper.class);
    private final WalletRuleServiceImpl rules = mock(WalletRuleServiceImpl.class);
    private final ThirdPartyPaymentPort bank = mock(ThirdPartyPaymentPort.class);
    private final VirtualWalletServiceImpl wallets =
            new VirtualWalletServiceImpl(accounts, ledger, rules, bank, Clock.systemUTC(), mock(WalletTransactionCache.class));

    private final WalletAccount buyer = wallet(101L, 7L, "CUSTOMER", "100");
    private final WalletAccount seller = wallet(202L, 7L, "MERCHANT", "0");

    @Test
    void firstVisitOpensWalletForCorrectOwnerAndRole() {
        when(accounts.findOwnerId(7L, "MERCHANT")).thenReturn(null);
        when(accounts.lockOwner(7L, "MERCHANT")).thenReturn(seller);
        WalletAccount opened = wallets.account(7L, "MERCHANT");
        assertThat(opened.getOwnerType()).isEqualTo("MERCHANT");
        verify(accounts).ensureOwner(7L, "MERCHANT");
    }

    @Test
    void rechargeCollectsFromBankOnceAndRecordsReward() {
        when(accounts.lockOwner(7L, "CUSTOMER")).thenReturn(buyer);
        when(rules.rewards())
                .thenReturn(
                        new RechargeRewardPolicy(
                                Map.of(new BigDecimal("100"), new BigDecimal("5"))));
        WalletTransaction row = wallets.recharge(7L, "CUSTOMER", new BigDecimal("100"), "r1");
        assertThat(row.getFromWalletId()).isNull();
        assertThat(row.getToWalletId()).isEqualTo(101L);
        assertThat(row.getBonusDelta()).isEqualByComparingTo("5");
        verify(bank).collect(anyString(), eq(new BigDecimal("100.00")));
        verify(ledger).insert(row);
    }

    @Test
    void withdrawalPaysOnlyNetToBank() {
        when(accounts.lockOwner(7L, "CUSTOMER")).thenReturn(buyer);
        when(rules.fees())
                .thenReturn(new WithdrawFeePolicy(new BigDecimal("0.1"), new BigDecimal("0.01")));
        WalletTransaction row =
                wallets.withdraw(7L, "CUSTOMER", new BigDecimal("50"), "demo-card", "w1");
        assertThat(row.getFromWalletId()).isEqualTo(101L);
        assertThat(row.getToWalletId()).isNull();
        assertThat(row.getFeeAmount()).isEqualByComparingTo("5");
        verify(bank).transfer(anyString(), eq("demo-card"), eq(new BigDecimal("45.00")));
        verify(ledger).insert(row);
    }

    @Test
    void paymentWritesOneTwoSidedEntryEvenOnRetry() {
        when(accounts.lockOwner(7L, "CUSTOMER")).thenReturn(buyer);
        when(accounts.lockOwner(7L, "MERCHANT")).thenReturn(seller);
        wallets.payOrderEscrow("ord1", 7L, 7L, new BigDecimal("30"));
        ArgumentCaptor<WalletTransaction> captured =
                ArgumentCaptor.forClass(WalletTransaction.class);
        verify(ledger).insert(captured.capture());
        WalletTransaction payment = captured.getValue();
        assertThat(payment.getFromWalletId()).isEqualTo(101L);
        assertThat(payment.getToWalletId()).isEqualTo(202L);
        assertThat(payment.getStatus()).isEqualTo("FROZEN");
        assertThat(buyer.getPrincipalBalance()).isEqualByComparingTo("70");
        assertThat(seller.getFrozenBalance()).isEqualByComparingTo("30");
        when(ledger.find("ord1", "ORDER_PAY_ESCROW")).thenReturn(payment);
        wallets.payOrderEscrow("ord1", 7L, 7L, new BigDecimal("30"));
        verify(ledger, times(1)).insert(any(WalletTransaction.class));
        assertThat(seller.getFrozenBalance()).isEqualByComparingTo("30");
    }

    @Test
    void settlementUnfreezesAndSecondCallLeavesBalanceAlone() {
        WalletTransaction original = pending();
        wallets.settleOrderEscrow("ord1");
        wallets.settleOrderEscrow("ord1");
        assertThat(original.getStatus()).isEqualTo("SUCCESS");
        assertThat(seller.getPrincipalBalance()).isEqualByComparingTo("30");
        assertThat(seller.getFrozenBalance()).isEqualByComparingTo("0");
        verify(ledger, times(1)).insert(any(WalletTransaction.class));
    }

    @Test
    void refundReturnsOriginalPaymentComposition() {
        WalletTransaction original = pending();
        original.setPrincipalDelta(new BigDecimal("25"));
        original.setBonusDelta(new BigDecimal("5"));
        wallets.refundOrderEscrow("ord1");
        wallets.refundOrderEscrow("ord1");
        assertThat(original.getStatus()).isEqualTo("REFUNDED");
        assertThat(buyer.getPrincipalBalance()).isEqualByComparingTo("125");
        assertThat(buyer.getBonusBalance()).isEqualByComparingTo("5");
        assertThat(seller.getFrozenBalance()).isEqualByComparingTo("0");
        verify(ledger, times(1)).insert(any(WalletTransaction.class));
    }

    @Test
    void afterSaleRefundCanDebitAnAlreadyWithdrawnPaymentWithoutTouchingOtherEscrow() {
        WalletTransaction original = pending();
        wallets.settleOrderEscrow("ord1");
        seller.setPrincipalBalance(new BigDecimal("5"));
        seller.setFrozenBalance(new BigDecimal("40"));

        wallets.refundAfterSale("ord1");
        wallets.refundAfterSale("ord1");

        assertThat(original.getStatus()).isEqualTo("REFUNDED");
        assertThat(buyer.getPrincipalBalance()).isEqualByComparingTo("130");
        assertThat(seller.getPrincipalBalance()).isEqualByComparingTo("-25");
        assertThat(seller.getFrozenBalance()).isEqualByComparingTo("40");
        verify(ledger).insert(argThat(row -> "ORDER_REFUND".equals(row.getTxType())));
    }

    @Test
    void activatingVipTwicePreservesAdjustedLimit() {
        when(accounts.lockOwner(7L, "CUSTOMER")).thenReturn(buyer);
        when(accounts.lockId(101L)).thenReturn(buyer);
        when(rules.credit())
                .thenReturn(
                        new elm.wallet.domain.OverdraftPolicy(
                                new BigDecimal("500"), 7, new BigDecimal("0.0005")));
        wallets.activateVip(7L);
        assertThat(buyer.isVipFlag()).isTrue();
        wallets.adjustLimit(101L, new BigDecimal("300"));
        wallets.activateVip(7L);
        assertThat(buyer.getOverdraftLimit()).isEqualByComparingTo("300");
    }

    @Test
    void batchAccruesOnceAndBankRepaymentClearsDates() {
        java.time.Clock fixed =
                Clock.fixed(
                        java.time.Instant.parse("2026-11-11T12:00:00Z"), java.time.ZoneOffset.UTC);
        VirtualWalletServiceImpl service =
                new VirtualWalletServiceImpl(accounts, ledger, rules, bank, fixed, mock(WalletTransactionCache.class));
        when(accounts.borrowers()).thenReturn(java.util.List.of(101L));
        when(accounts.lockId(101L)).thenReturn(buyer);
        when(accounts.lockOwner(7L, "CUSTOMER")).thenReturn(buyer);
        when(rules.credit())
                .thenReturn(
                        new elm.wallet.domain.OverdraftPolicy(
                                new BigDecimal("500"), 7, new BigDecimal("0.0005")));
        buyer.setUsedOverdraft(new BigDecimal("100"));
        buyer.setOverdraftSince(java.time.LocalDateTime.of(2026, 11, 1, 12, 0));
        WalletInterestJob job = new WalletInterestJob(accounts, service, fixed);
        job.daily();
        job.daily();
        assertThat(buyer.getAccruedInterest()).isEqualByComparingTo("0.15");
        service.repay(7L, new BigDecimal("100.15"), "repay1");
        assertThat(buyer.getOverdraftSince()).isNull();
        assertThat(buyer.getUsedOverdraft()).isEqualByComparingTo("0");
        verify(bank).collect(anyString(), eq(new BigDecimal("100.15")));
        verify(ledger, times(2)).insert(any(WalletTransaction.class));
    }

    @Test
    void conflictingTerminalOperationsAreRejected() {
        WalletTransaction payment = pending();
        wallets.settleOrderEscrow("ord1");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> wallets.refundOrderEscrow("ord1"))
                .isInstanceOf(elm.common.exception.BusinessException.class);
        assertThat(payment.getStatus()).isEqualTo("SUCCESS");
    }

    @Test
    void fullyDiscountedWalletOrderKeepsBalancesAndCanFinish() {
        when(accounts.lockOwner(7L, "CUSTOMER")).thenReturn(buyer);
        when(accounts.lockOwner(7L, "MERCHANT")).thenReturn(seller);
        wallets.payOrderEscrow("free", 7L, 7L, BigDecimal.ZERO);
        ArgumentCaptor<WalletTransaction> payment =
                ArgumentCaptor.forClass(WalletTransaction.class);
        verify(ledger).insert(payment.capture());
        when(ledger.find("free", "ORDER_PAY_ESCROW")).thenReturn(payment.getValue());
        when(accounts.lockId(202L)).thenReturn(seller);
        wallets.settleOrderEscrow("free");
        assertThat(payment.getValue().getStatus()).isEqualTo("SUCCESS");
        assertThat(buyer.getPrincipalBalance()).isEqualByComparingTo("100");
        assertThat(seller.getPrincipalBalance()).isEqualByComparingTo("0");
    }

    private WalletTransaction pending() {
        WalletTransaction payment = new WalletTransaction();
        payment.setBizNo("ord1");
        payment.setFromWalletId(101L);
        payment.setToWalletId(202L);
        payment.setAmount(new BigDecimal("30"));
        payment.setPrincipalDelta(payment.getAmount());
        payment.setBonusDelta(BigDecimal.ZERO);
        payment.setOverdraftDelta(BigDecimal.ZERO);
        payment.setStatus("FROZEN");
        seller.setFrozenBalance(payment.getAmount());
        when(ledger.find("ord1", "ORDER_PAY_ESCROW")).thenReturn(payment);
        when(accounts.lockId(101L)).thenReturn(buyer);
        when(accounts.lockId(202L)).thenReturn(seller);
        return payment;
    }

    private WalletAccount wallet(long id, long owner, String role, String principal) {
        WalletAccount account = new WalletAccount();
        account.setId(id);
        account.setOwnerId(owner);
        account.setOwnerType(role);
        account.setPrincipalBalance(new BigDecimal(principal));
        account.setBonusBalance(BigDecimal.ZERO);
        account.setFrozenBalance(BigDecimal.ZERO);
        account.setOverdraftLimit(BigDecimal.ZERO);
        account.setUsedOverdraft(BigDecimal.ZERO);
        account.setAccruedInterest(BigDecimal.ZERO);
        return account;
    }
}
