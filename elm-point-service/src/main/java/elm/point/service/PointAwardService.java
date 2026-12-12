package elm.point.service;

import elm.common.event.OrderCompletedEvent;
import elm.point.mapper.OrderEarnRuleRow;
import elm.point.mapper.PointRuleMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class PointAwardService {

    private final PointRuleMapper rules;
    private final PointLedgerService ledger;

    public void awardCompletedOrder(OrderCompletedEvent event) {
        if (event.getUserId() == null || event.getUserId() <= 0
                || event.getOrderNo() == null || event.getOrderNo().isBlank()
                || event.getAmountCents() == null || event.getAmountCents() < 0
                || event.getCompletedAt() == null) {
            throw new IllegalArgumentException("订单完成事件缺少有效的积分业务数据");
        }

        LocalDateTime completedAt = LocalDateTime.parse(event.getCompletedAt());
        OrderEarnRuleRow rule = rules.findOrderEarnRule(completedAt.toLocalDate());
        BigDecimal amount = BigDecimal.valueOf(event.getAmountCents(), 2);
        if (rule == null || amount.compareTo(rule.getMinOrderAmount()) < 0) {
            return;
        }

        int points = switch (rule.getEarnType()) {
            case "FIXED" -> rule.getFixedPoints();
            case "RATIO" -> amount.multiply(rule.getRatio()).setScale(0, RoundingMode.DOWN).intValueExact();
            default -> throw new IllegalStateException("未知的订单积分获取规则类型");
        };
        if (points > 0) {
            ledger.earn(event.getUserId(), "ORDER", event.getOrderNo(), points,
                    completedAt.plusDays(rule.getValidDays()));
        }
    }
}
