package elm.point.service;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.point.domain.PointLedger;
import elm.point.domain.PointLot;
import elm.point.mapper.PointAccountRow;
import elm.point.mapper.PointLedgerMapper;
import elm.point.vo.PointTransactionVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PointLedgerService {

    private final PointLedgerMapper mapper;
    private final Clock clock;

    @Transactional
    public void earn(long userId, String sourceType, String sourceNo, int points, LocalDateTime expiresAt) {
        mapper.ensureAccount(userId);
        PointAccountRow account = mapper.lockAccount(userId);

        // 入账只新增一个批次，不需要读入已有批次。
        PointLedger ledger = new PointLedger(userId, account.getBalance(), List.of());
        PointLot lot = ledger.earn(sourceType, sourceNo, points, expiresAt);
        mapper.updateEarned(account.getId(), ledger.balance(), points);
        mapper.insertLot(account.getId(), lot);
        mapper.insertEarn(UUID.randomUUID().toString(), sourceType + ":" + sourceNo, userId,
                sourceType, points, ledger.balance(), LocalDateTime.now(clock));
    }

    @Transactional(readOnly = true)
    public PageResult<PointTransactionVO> listMine(PageQuery query) {
        long userId = UserContext.requireRole(UserRole.CUSTOMER, "仅顾客可以查询积分明细");
        query.normalize();
        long offset = (query.getPage() - 1L) * query.getPageSize();
        long total = mapper.countTransactions(userId);
        List<PointTransactionVO> records = mapper.pageTransactions(userId, query.getPageSize(), offset).stream()
                .map(row -> new PointTransactionVO(row.getTxNo(), row.getBizNo(), row.getTxType(), row.getSourceType(),
                        row.getPoints(), row.getBalanceAfter(), row.getRemark(), row.getCreatedAt()))
                .toList();
        return new PageResult<>(records, total, query.getPage(), query.getPageSize());
    }
}
