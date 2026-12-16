package elm.trade.domain;

import elm.common.event.OrderCreatedEvent;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;

import java.util.List;

/**
 * 下单同步阶段准备好的订单快照。
 *
 * <p>价格、优惠、地址已定格，Redis 库存已预扣，但订单主表与明细尚未写入 MySQL。 事件投递成功后接口立即返回，落库由 {@code OrderAsyncWriter} 在消费端完成。
 */
public record PreparedOrder(
        Order order,
        List<OrderDetail> details,
        String shopName,
        String reservationId,
        OrderCreatedEvent event) {}
