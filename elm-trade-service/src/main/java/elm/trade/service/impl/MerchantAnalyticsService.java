package elm.trade.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.api.client.ShopClient;
import elm.common.OrderStatus;
import elm.common.exception.ParamException;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.vo.MerchantAnalyticsVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 商家端单店经营数据统计服务。 */
@Service
@RequiredArgsConstructor
public class MerchantAnalyticsService {
    private static final int TOP_ITEMS_LIMIT = 8;

    private final OrderMapper orderMapper;
    private final OrderDetailMapper orderDetailMapper;
    private final ShopClient shopClient;
    private final Clock clock;

    public MerchantAnalyticsVO summarize(Long merchantId, Long shopId, Integer requestedDays) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }
        shopClient.assertOwnedBy(shopId, merchantId);

        int days = normalizeDays(requestedDays);
        LocalDate today = LocalDate.now(clock);
        LocalDate startDate = today.minusDays(days - 1L);
        LocalDateTime startTime = startDate.atStartOfDay();

        List<Order> periodOrders =
                orderMapper.selectList(
                        new LambdaQueryWrapper<Order>()
                                .eq(Order::getShopId, shopId)
                                .ge(Order::getCreatedAt, startTime)
                                .orderByAsc(Order::getCreatedAt));

        Map<LocalDate, DailyAccumulator> dailyMap = new LinkedHashMap<>();
        for (int i = 0; i < days; i++) {
            dailyMap.put(startDate.plusDays(i), new DailyAccumulator());
        }

        BigDecimal totalTurnover = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal todayTurnover = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int totalOrders = 0;
        int validOrders = 0;
        int completedOrders = 0;
        int cancelledOrders = 0;
        int pendingOrders = 0;
        int todayOrders = 0;
        List<Long> validOrderIds = new ArrayList<>();

        if (periodOrders != null) {
            for (Order order : periodOrders) {
                totalOrders++;
                LocalDate orderDate =
                        order.getCreatedAt() == null ? today : order.getCreatedAt().toLocalDate();
                DailyAccumulator bucket = dailyMap.get(orderDate);

                if (Objects.equals(order.getStatus(), OrderStatus.CANCELLED)) {
                    cancelledOrders++;
                    if (bucket != null) {
                        bucket.cancelledOrders++;
                    }
                    continue;
                }

                BigDecimal revenue = revenueOf(order);
                validOrders++;
                totalTurnover = totalTurnover.add(revenue);
                if (order.getId() != null) {
                    validOrderIds.add(order.getId());
                }
                if (Objects.equals(order.getStatus(), OrderStatus.COMPLETED)) {
                    completedOrders++;
                } else {
                    pendingOrders++;
                }
                if (today.equals(orderDate)) {
                    todayOrders++;
                    todayTurnover = todayTurnover.add(revenue);
                }
                if (bucket != null) {
                    bucket.validOrders++;
                    bucket.turnover = bucket.turnover.add(revenue);
                }
            }
        }

        BigDecimal avgOrderAmount =
                validOrders == 0
                        ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                        : totalTurnover.divide(
                                BigDecimal.valueOf(validOrders), 2, RoundingMode.HALF_UP);
        double completionRate =
                validOrders == 0
                        ? 0.0
                        : BigDecimal.valueOf(completedOrders * 100.0 / validOrders)
                                .setScale(1, RoundingMode.HALF_UP)
                                .doubleValue();

        List<MerchantAnalyticsVO.DailyTrend> dailyTrends = new ArrayList<>(days);
        for (Map.Entry<LocalDate, DailyAccumulator> entry : dailyMap.entrySet()) {
            DailyAccumulator acc = entry.getValue();
            dailyTrends.add(
                    new MerchantAnalyticsVO.DailyTrend(
                            entry.getKey().toString(),
                            acc.turnover.setScale(2, RoundingMode.HALF_UP),
                            acc.validOrders,
                            acc.cancelledOrders));
        }

        List<MerchantAnalyticsVO.TopItem> topItems = aggregateTopItems(validOrderIds);

        return new MerchantAnalyticsVO(
                shopId,
                days,
                totalTurnover,
                todayTurnover,
                totalOrders,
                validOrders,
                completedOrders,
                cancelledOrders,
                pendingOrders,
                todayOrders,
                avgOrderAmount,
                completionRate,
                dailyTrends,
                topItems);
    }

    private List<MerchantAnalyticsVO.TopItem> aggregateTopItems(List<Long> validOrderIds) {
        if (validOrderIds.isEmpty()) {
            return List.of();
        }
        List<OrderDetail> details =
                orderDetailMapper.selectList(
                        new LambdaQueryWrapper<OrderDetail>()
                                .in(OrderDetail::getOrderId, validOrderIds));
        if (details == null || details.isEmpty()) {
            return List.of();
        }
        Map<String, ItemAccumulator> itemMap = new LinkedHashMap<>();
        for (OrderDetail detail : details) {
            String name = detail.getItemName() == null ? "未知商品" : detail.getItemName();
            Integer type = detail.getItemType();
            String key = (type == null ? "0" : type.toString()) + ":" + name;
            ItemAccumulator acc =
                    itemMap.computeIfAbsent(key, ignored -> new ItemAccumulator(name, type));
            acc.quantity += detail.getQuantity() == null ? 0 : detail.getQuantity();
            if (detail.getAmount() != null) {
                acc.salesAmount = acc.salesAmount.add(detail.getAmount());
            }
        }
        return itemMap.values().stream()
                .sorted(
                        Comparator.comparingInt((ItemAccumulator a) -> a.quantity)
                                .reversed()
                                .thenComparing(
                                        Comparator.comparing((ItemAccumulator a) -> a.salesAmount)
                                                .reversed()))
                .limit(TOP_ITEMS_LIMIT)
                .map(
                        a ->
                                new MerchantAnalyticsVO.TopItem(
                                        a.itemName,
                                        a.itemType,
                                        a.quantity,
                                        a.salesAmount.setScale(2, RoundingMode.HALF_UP)))
                .toList();
    }

    private static int normalizeDays(Integer requestedDays) {
        if (requestedDays == null || requestedDays <= 7) {
            return 7;
        }
        if (requestedDays <= 14) {
            return 14;
        }
        return 30;
    }

    private static BigDecimal revenueOf(Order order) {
        BigDecimal value =
                order.getPayableAmount() != null ? order.getPayableAmount() : order.getAmount();
        return value == null ? BigDecimal.ZERO : value;
    }

    private static final class DailyAccumulator {
        BigDecimal turnover = BigDecimal.ZERO;
        int validOrders;
        int cancelledOrders;
    }

    private static final class ItemAccumulator {
        final String itemName;
        final Integer itemType;
        int quantity;
        BigDecimal salesAmount = BigDecimal.ZERO;

        ItemAccumulator(String itemName, Integer itemType) {
            this.itemName = itemName;
            this.itemType = itemType;
        }
    }
}
