package elm.point.service;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.point.domain.PointAllocation;
import elm.point.domain.PointLedger;
import elm.point.domain.PointLot;
import elm.point.domain.PointSpend;
import elm.point.mapper.PointAccountRow;
import elm.point.mapper.PointLedgerMapper;
import elm.point.mapper.PointSpendMapper;
import elm.point.vo.PointBalanceVO;
import elm.point.vo.PointTransactionVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PointLedgerService {

    private final PointLedgerMapper mapper;
    private final PointSpendMapper spends;
    private final PointQueryCache cache;
    private final Clock clock;

    @Transactional
    public void earn(long userId, String sourceType, String sourceNo, int points, LocalDateTime expiresAt) {
        mapper.ensureAccount(userId);
        PointAccountRow account = mapper.lockAccount(userId);

        String bizNo = sourceType + ":" + sourceNo;
        Long existingOwner = mapper.findEarnOwner(bizNo);
        if (existingOwner != null) {
            if (existingOwner != userId) {
                throw new BusinessException("该积分入账编号已属于另一位顾客");
            }
            return;
        }

        // 入账只新增一个批次，不需要读入已有批次。
        PointLedger ledger = new PointLedger(userId, account.getBalance(), List.of());
        PointLot lot = ledger.earn(sourceType, sourceNo, points, expiresAt);
        mapper.updateEarned(account.getId(), ledger.balance(), points);
        mapper.insertLot(account.getId(), lot);
        recordTransaction(bizNo, userId, "EARN", sourceType, points, ledger.balance(), 0);
        cache.accountChanged(account.getId());
    }

    @Transactional
    public void expireLot(long lotId, LocalDateTime cutoff) {
        Long userId = mapper.findLotOwner(lotId);
        if (userId == null) {
            return;
        }
        PointAccountRow account = mapper.lockAccount(userId);
        PointLot lot = mapper.lockDueLot(lotId, account.getId(), cutoff);
        if (lot == null) {
            return;
        }

        int expired = lot.remaining();
        PointLedger ledger = new PointLedger(userId, account.getBalance(), List.of(lot));
        ledger.expire(cutoff);
        mapper.clearRemaining(lotId);
        mapper.updateBalance(account.getId(), ledger.balance());
        recordTransaction("LOT:" + lotId, userId, "EXPIRE", lot.sourceType(), expired, ledger.balance(), 0);
        cache.accountChanged(account.getId());
    }

    /** 调用方已在同一个事务内持有账户和批次的行锁。 */
    void spendLocked(long accountId, PointLedger ledger, String bizNo, String sourceType,
            int points, long discountCents, LocalDateTime now) {
        PointSpend spend = ledger.spend(bizNo, points, now);
        mapper.updateSpent(accountId, ledger.balance(), spend.points());
        Set<Long> spentLotIds = spend.allocations().stream().map(PointAllocation::lotId)
                .collect(Collectors.toSet());
        for (PointLot lot : ledger.lots()) {
            if (spentLotIds.contains(lot.id())) {
                mapper.updateRemaining(lot.id(), lot.remaining());
            }
        }
        recordTransaction(bizNo, ledger.userId(), "SPEND", sourceType,
                spend.points(), ledger.balance(), discountCents);
        long txId = spends.findSpend(bizNo).getId();
        for (PointAllocation allocation : spend.allocations()) {
            spends.insertAllocation(txId, allocation);
        }
        cache.accountChanged(accountId);
    }

    void recordTransaction(
            String bizNo, long userId, String type, String sourceType, int points, int balance, long discountCents) {
        mapper.insertTransaction(UUID.randomUUID().toString(), bizNo, userId, type,
                sourceType, points, balance, discountCents, LocalDateTime.now(clock));
    }

    @Transactional(readOnly = true)
    public PointBalanceVO balanceMine() {
        long userId = UserContext.requireRole(UserRole.CUSTOMER, "仅顾客可以查询积分余额");
        return cache.readBalance(userId,
                () -> new PointBalanceVO(mapper.availablePoints(userId, LocalDateTime.now(clock))));
    }

    @Transactional(readOnly = true)
    public PageResult<PointTransactionVO> listMine(PageQuery query) {
        long userId = UserContext.requireRole(UserRole.CUSTOMER, "仅顾客可以查询积分明细");
        query.normalize();
        return cache.readTransactions(userId, query, () -> {
            long offset = (query.getPage() - 1L) * query.getPageSize();
            long total = mapper.countTransactions(userId);
            List<PointTransactionVO> records = mapper.pageTransactions(userId, query.getPageSize(), offset).stream()
                    .map(row -> new PointTransactionVO(row.getTxNo(), row.getBizNo(), row.getTxType(),
                            row.getSourceType(), row.getPoints(), row.getBalanceAfter(), row.getRemark(),
                            row.getCreatedAt()))
                    .toList();
            return new PageResult<>(records, total, query.getPage(), query.getPageSize());
        });
    }
}
