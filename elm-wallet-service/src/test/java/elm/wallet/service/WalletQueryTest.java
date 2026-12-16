package elm.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.common.PageQuery;
import elm.wallet.domain.OverdraftPolicy;
import elm.wallet.entity.*;
import elm.wallet.mapper.*;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

class WalletQueryTest {
    private final VirtualWalletServiceImpl wallets = mock(VirtualWalletServiceImpl.class);
    private final WalletRuleServiceImpl rules = mock(WalletRuleServiceImpl.class);
    private final WalletAccountMapper accounts = mock(WalletAccountMapper.class);
    private final WalletTransactionMapper ledger = mock(WalletTransactionMapper.class);
    private final WalletQuery queries = new WalletQuery(wallets, rules, accounts, ledger,
            new WalletTransactionCache(accounts, null, null, false,
                    new WalletCacheMetrics(new SimpleMeterRegistry())),
            new WalletBalanceCache(accounts, null, null, false,
                    new WalletCacheMetrics(new SimpleMeterRegistry())));

    @Test
    void balanceIncludesOnlyAvailableFundsAndBlocksCreditWhenOverdue() {
        WalletAccount wallet = account();
        when(wallets.account(4, "CUSTOMER")).thenReturn(wallet);
        when(rules.credit()).thenReturn(new OverdraftPolicy(BigDecimal.TEN, 7, BigDecimal.ZERO));
        assertThat(queries.detail(4, "CUSTOMER").balance().availableBalance())
                .isEqualByComparingTo("13");
        Page<WalletAccount> page = new Page<>(1, 10, 1);
        page.setRecords(List.of(wallet));
        when(accounts.selectPage(any(), any())).thenReturn(page);
        wallet.setAccruedInterest(BigDecimal.ONE);
        wallet.setOverdraftSince(LocalDateTime.of(2026, 11, 1, 12, 0));
        var account = queries.accounts(new PageQuery()).getRecords().get(0);
        assertThat(account.availableCredit()).isEqualByComparingTo("0");
        assertThat(account.graceEndsOn()).isEqualTo("2026-11-08");
    }

    @Test
    void entriesShowDirectionRelativeToCurrentWallet() {
        when(wallets.account(4, "MERCHANT")).thenReturn(account());
        Page<WalletTransaction> page = new Page<>(1, 10, 3);
        page.setRecords(
                List.of(entry(10L, "FROZEN"), entry(10L, "SUCCESS"), entry(null, "SUCCESS")));
        when(ledger.selectPage(any(), any())).thenReturn(page);
        var result = queries.transactions(4, "MERCHANT", new PageQuery(), "ORDER_PAY_ESCROW");
        assertThat(result.getRecords())
                .extracting(WalletQuery.Entry::direction)
                .containsExactly("冻结中", "收入", "支出");
        assertThat(result.getTotal()).isEqualTo(3L);
    }

    private WalletTransaction entry(Long destination, String status) {
        WalletTransaction row = new WalletTransaction();
        row.setToWalletId(destination);
        row.setStatus(status);
        return row;
    }

    private WalletAccount account() {
        WalletAccount row = new WalletAccount();
        row.apply(new elm.wallet.domain.VirtualWallet());
        row.setId(10L);
        row.setOwnerId(4L);
        row.setPrincipalBalance(BigDecimal.TEN);
        row.setBonusBalance(new BigDecimal("3"));
        return row;
    }
}
