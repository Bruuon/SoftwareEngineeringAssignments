package elm.point.service;

import elm.api.dto.PointDeduction;
import elm.api.dto.PointDeductionResult;
import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;
import elm.point.domain.PointAllocation;
import elm.point.domain.PointLedger;
import elm.point.domain.PointLot;
import elm.point.domain.PointSpend;
import elm.point.mapper.PointAccountRow;
import elm.point.mapper.PointDeductionRuleRow;
import elm.point.mapper.PointLedgerMapper;
import elm.point.mapper.PointRuleMapper;
import elm.point.mapper.PointSpendMapper;
import elm.point.mapper.PointSpendRow;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PointDeductionService {

    private static final PointDeductionResult NO_DEDUCTION = new PointDeductionResult(0, 0);

    private final PointLedgerMapper accounts;
    private final PointSpendMapper spends;
    private final PointRuleMapper rules;
    private final PointLedgerService ledgerService;
    private final Clock clock;

    @Transactional
    public PointDeductionResult deduct(PointDeduction request) {
        String bizNo = orderKey(request.orderNo());
        if (request.userId() <= 0 || request.payableCents() < 0 || request.requestedPoints() <= 0) {
            throw new ParamException("积分抵扣参数无效");
        }

        PointAccountRow account = accounts.lockAccount(request.userId());
        PointSpendRow previous = spends.findSpend(bizNo);
        if (previous != null) {
            if (previous.getUserId() != request.userId()) {
                throw new BusinessException("该订单抵扣记录属于另一位顾客");
            }
            return new PointDeductionResult(previous.getPoints(), previous.getDiscountCents());
        }
        if (account == null || request.payableCents() == 0) {
            return NO_DEDUCTION;
        }

        LocalDateTime now = LocalDateTime.now(clock);
        PointDeductionRuleRow rule = rules.findOrderDeductionRule(now.toLocalDate());
        if (rule == null || BigDecimal.valueOf(request.payableCents(), 2).compareTo(rule.getMinOrderAmount()) < 0) {
            return NO_DEDUCTION;
        }
        List<PointLot> lots = accounts.lockSpendableLots(account.getId(), now);
        int available = lots.stream().mapToInt(PointLot::remaining).sum();
        PointDeductionResult deduction = calculate(request, rule, available);
        if (deduction.points() == 0) {
            return deduction;
        }

        PointLedger ledger = new PointLedger(request.userId(), account.getBalance(), lots);
        PointSpend spend = ledger.spend(bizNo, deduction.points(), now);
        accounts.updateSpent(account.getId(), ledger.balance(), spend.points());
        Set<Long> spentLotIds = spend.allocations().stream().map(PointAllocation::lotId)
                .collect(Collectors.toSet());
        saveLots(ledger.lots().stream().filter(lot -> spentLotIds.contains(lot.id())).toList());
        ledgerService.recordTransaction(bizNo, request.userId(), "SPEND", "ORDER",
                spend.points(), ledger.balance(), deduction.discountCents());
        long txId = spends.findSpend(bizNo).getId();
        for (PointAllocation allocation : spend.allocations()) {
            spends.insertAllocation(txId, allocation);
        }
        return deduction;
    }

    @Transactional
    public void refund(String orderNo) {
        String bizNo = orderKey(orderNo);
        PointSpendRow spend = spends.findSpend(bizNo);
        if (spend == null) {
            return;
        }

        PointAccountRow account = accounts.lockAccount(spend.getUserId());
        if (spends.findRefundId(bizNo) != null) {
            return;
        }

        LocalDateTime now = LocalDateTime.now(clock);
        List<PointAllocation> allocations = spends.listReturnableAllocations(spend.getId(), now);
        if (allocations.isEmpty()) {
            return;
        }
        List<PointLot> lots = allocations.stream()
                .map(allocation -> accounts.lockLot(allocation.lotId(), account.getId()))
                .toList();
        PointLedger ledger = new PointLedger(spend.getUserId(), account.getBalance(), lots);
        ledger.refund(allocations);
        saveLots(ledger.lots());
        accounts.updateBalance(account.getId(), ledger.balance());
        int refunded = allocations.stream().mapToInt(PointAllocation::points).sum();
        ledgerService.recordTransaction(bizNo, spend.getUserId(), "REFUND", "ORDER",
                refunded, ledger.balance(), 0);
    }

    private static PointDeductionResult calculate(PointDeduction request, PointDeductionRuleRow rule,
            int available) {
        Integer rate = rule.getPointsPerYuan();
        BigDecimal ratio = rule.getMaxDeductRatio();
        if (rate == null || rate <= 0 || ratio == null || ratio.signum() < 0 || ratio.compareTo(BigDecimal.ONE) > 0) {
            throw new BusinessException("积分抵扣规则配置无效");
        }

        BigDecimal capCents = BigDecimal.valueOf(request.payableCents())
                .multiply(ratio).setScale(0, RoundingMode.DOWN);
        BigDecimal pointsPerYuan = BigDecimal.valueOf(rate);
        BigDecimal capPoints = capCents.multiply(pointsPerYuan).movePointLeft(2);
        BigDecimal target = capPoints.min(BigDecimal.valueOf(Math.min(request.requestedPoints(), available)))
                .setScale(0, RoundingMode.DOWN);
        BigDecimal discount = target.movePointRight(2).divide(pointsPerYuan, 0, RoundingMode.DOWN);
        int used = discount.multiply(pointsPerYuan).movePointLeft(2)
                .setScale(0, RoundingMode.UP).intValueExact();
        return new PointDeductionResult(used, discount.longValueExact());
    }

    private void saveLots(List<PointLot> lots) {
        for (PointLot lot : lots) {
            accounts.updateRemaining(lot.id(), lot.remaining());
        }
    }

    private static String orderKey(String orderNo) {
        if (orderNo == null || orderNo.isBlank() || orderNo.length() > 32) {
            throw new ParamException("订单号无效");
        }
        return "ORDER:" + orderNo;
    }
}
