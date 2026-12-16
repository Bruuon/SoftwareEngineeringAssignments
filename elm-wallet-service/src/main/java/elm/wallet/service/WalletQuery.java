package elm.wallet.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.wallet.dto.WalletRuleData;
import elm.wallet.entity.*;
import elm.wallet.mapper.*;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class WalletQuery {
    private final VirtualWalletServiceImpl wallets;
    private final WalletRuleServiceImpl rules;
    private final WalletAccountMapper accounts;
    private final WalletTransactionMapper ledger;
    private final WalletTransactionCache transactionCache;
    private final WalletBalanceCache balanceCache;

    public record Balance(
            Long id,
            long ownerId,
            String ownerType,
            boolean vipFlag,
            BigDecimal principalBalance,
            BigDecimal bonusBalance,
            BigDecimal availableBalance,
            BigDecimal frozenBalance,
            BigDecimal overdraftLimit,
            BigDecimal availableCredit,
            BigDecimal usedOverdraft,
            BigDecimal accruedInterest,
            LocalDate graceEndsOn) {}

    public record Details(Balance balance, List<WalletRuleData> rules) {}

    public record Entry(
            String txNo,
            String bizNo,
            String txType,
            String status,
            String direction,
            BigDecimal amount,
            BigDecimal feeAmount,
            BigDecimal bonusDelta,
            LocalDateTime createdAt) {}

    public Details detail(long owner, String role) {
        int graceDays = rules.credit().graceDays();
        return new Details(
                balanceCache.read(
                        owner, role, () -> balance(wallets.account(owner, role), graceDays)),
                rules.list().stream()
                        .filter(rule -> Boolean.TRUE.equals(rule.getEnabled()))
                        .map(WalletRuleData::from)
                        .toList());
    }

    private Balance balance(WalletAccount row, int graceDays) {
        BigDecimal capacity =
                row.getAccruedInterest().signum() > 0
                        ? BigDecimal.ZERO
                        : row.getOverdraftLimit().subtract(row.getUsedOverdraft());
        LocalDate deadline =
                row.getOverdraftSince() == null
                        ? null
                        : row.getOverdraftSince().toLocalDate().plusDays(graceDays);
        return new Balance(
                row.getId(),
                row.getOwnerId(),
                row.getOwnerType(),
                row.isVipFlag(),
                row.getPrincipalBalance(),
                row.getBonusBalance(),
                row.getPrincipalBalance().add(row.getBonusBalance()),
                row.getFrozenBalance(),
                row.getOverdraftLimit(),
                capacity,
                row.getUsedOverdraft(),
                row.getAccruedInterest(),
                deadline);
    }

    public PageResult<Balance> accounts(PageQuery query) {
        query.normalize();
        int days = rules.credit().graceDays();
        Page<WalletAccount> rows =
                accounts.selectPage(
                        new Page<>(query.getPage(), query.getPageSize()),
                        new QueryWrapper<WalletAccount>().orderByAsc("id"));
        return new PageResult<>(
                rows.getRecords().stream().map(row -> balance(row, days)).toList(),
                rows.getTotal(),
                query.getPage(),
                query.getPageSize());
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public PageResult<Entry> transactions(long owner, String role, PageQuery query, String type) {
        query.normalize();
        String filter = type == null || type.isBlank() ? "" : type;
        return transactionCache.read(owner, role, query, filter,
                () -> wallets.account(owner, role).getId(), id -> transactionPage(id, query, filter));
    }

    private PageResult<Entry> transactionPage(long id, PageQuery query, String type) {
        QueryWrapper<WalletTransaction> filter = new QueryWrapper<>();
        filter.and(group -> group.eq("from_wallet_id", id).or().eq("to_wallet_id", id))
                .eq(type != null && !type.isBlank(), "tx_type", type)
                .orderByDesc("created_at", "id");
        Page<WalletTransaction> page =
                ledger.selectPage(new Page<>(query.getPage(), query.getPageSize()), filter);
        return new PageResult<>(
                page.getRecords().stream().map(tx -> entry(tx, id)).toList(),
                page.getTotal(),
                query.getPage(),
                query.getPageSize());
    }

    private Entry entry(WalletTransaction row, long id) {
        String direction = "支出";
        if (Objects.equals(row.getToWalletId(), id)) {
            direction = "FROZEN".equals(row.getStatus()) ? "冻结中" : "收入";
        }
        return new Entry(
                row.getTxNo(),
                row.getBizNo(),
                row.getTxType(),
                row.getStatus(),
                direction,
                row.getAmount(),
                row.getFeeAmount(),
                row.getBonusDelta(),
                row.getCreatedAt());
    }
}
