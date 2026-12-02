package elm.wallet.service;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class VirtualWalletServiceImplTest {
    private final WalletAccountMapper accounts = mock(WalletAccountMapper.class);
    private final WalletTransactionMapper ledger = mock(WalletTransactionMapper.class);
    private final WalletRuleServiceImpl rules = mock(WalletRuleServiceImpl.class);
    private final ThirdPartyPaymentPort bank = mock(ThirdPartyPaymentPort.class);
    private final VirtualWalletServiceImpl wallets =
            new VirtualWalletServiceImpl(accounts, ledger, rules, bank, Clock.systemUTC());

    private final WalletAccount buyer = wallet(101L, 7L, "CUSTOMER", "100");
    private final WalletAccount seller = wallet(202L, 7L, "MERCHANT", "0");

    @Test
    void firstVisitOpensWalletForCorrectOwnerAndRole() {
        when(accounts.lockOwner(7L, "MERCHANT")).thenReturn(null, seller);
        WalletAccount opened = wallets.account(7L, "MERCHANT");
        assertThat(opened.getOwnerType()).isEqualTo("MERCHANT");
        verify(accounts).insert(any(WalletAccount.class));
    }

    @Test
    void rechargeCollectsFromBankOnceAndRecordsReward() {
        when(accounts.lockOwner(7L, "CUSTOMER")).thenReturn(buyer);
        when(rules.rewards()).thenReturn(new RechargeRewardPolicy(Map.of(new BigDecimal("100"), new BigDecimal("5"))));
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
        when(rules.fees()).thenReturn(new WithdrawFeePolicy(new BigDecimal("0.1"), new BigDecimal("0.01")));
        WalletTransaction row = wallets.withdraw(7L, "CUSTOMER", new BigDecimal("50"), "demo-card", "w1");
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
        ArgumentCaptor<WalletTransaction> captured = ArgumentCaptor.forClass(WalletTransaction.class);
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
