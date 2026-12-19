package elm.trade.service.impl;

import elm.trade.entity.Order;
import elm.trade.mapper.OrderMapper;
import elm.trade.service.OrderPendingStore;
import elm.trade.service.StockReservation;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 预扣超时回补。
 *
 * <p>消息消费长时间没有确认预扣（例如消费者异常、消息堆积），说明这单大概率没有落库。
 * 定时任务把库存还回 Redis，并标记取消，消费者后续处理时改为补偿而不是落库。
 * 若订单其实已经落库（只是确认预扣失败），只清理预扣凭证，不回补库存，避免超卖。
 */
@Slf4j
@Component
public class OrderStockReservationSweeper {

    private final StockReservation stockReservation;
    private final OrderPendingStore pendingStore;
    private final OrderMapper orders;

    public OrderStockReservationSweeper(
            StockReservation stockReservation,
            OrderPendingStore pendingStore,
            OrderMapper orders,
            @Value("${elm.order-async.stock.sweeper-enabled:true}") boolean enabled) {
        this.stockReservation = stockReservation;
        this.pendingStore = pendingStore;
        this.orders = orders;
        this.enabled = enabled;
    }

    private final boolean enabled;

    @Scheduled(fixedDelayString = "${elm.order-async.stock.sweep-delay-ms:10000}")
    public void sweep() {
        if (!enabled) {
            return;
        }
        for (String reservationId : stockReservation.expiredReservationIds()) {
            try {
                String orderNo = stockReservation.orderNoOf(reservationId);
                Long orderId = stockReservation.orderIdOf(reservationId);
                if (orderNo != null && persisted(orderNo)) {
                    // 订单其实已经落库，只是确认预扣失败：只清理凭证，不能把库存加回去
                    stockReservation.confirm(reservationId);
                    continue;
                }
                stockReservation.release(reservationId);
                if (orderNo != null) {
                    pendingStore.markCancelled(orderNo);
                }
                if (orderId != null) {
                    pendingStore.remove(orderId);
                }
                log.warn("预扣超时未确认，已回补库存 reservationId={} orderNo={}", reservationId, orderNo);
            } catch (RuntimeException ex) {
                log.warn("处理超时预扣失败 reservationId={}", reservationId, ex);
            }
        }
    }

    private boolean persisted(String orderNo) {
        return orders.selectCount(
                        new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Order>()
                                .eq(Order::getOrderNo, orderNo))
                > 0;
    }
}
