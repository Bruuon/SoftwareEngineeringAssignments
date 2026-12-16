package elm.trade.service.impl;

import elm.api.client.ShopClient;
import elm.common.event.OrderCreatedEvent;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.service.OrderPendingStore;
import elm.trade.service.StockReservation;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

/** 订单创建事件的消费端：把订单主表与明细异步写入 MySQL，并扣减数据库库存。 */
@Service
@RequiredArgsConstructor
public class OrderAsyncWriter {

    private final OrderMapper orders;
    private final OrderDetailMapper details;
    private final ShopClient shopClient;
    private final StockReservation stockReservation;
    private final OrderPendingStore pendingStore;
    private final OrderCompensation compensation;
    private final OrderQueryCache orderCache;

    public void persist(OrderCreatedEvent event) {
        throw new UnsupportedOperationException();
    }

    static Order toOrder(OrderCreatedEvent event) {
        return null;
    }

    static OrderDetail toDetail(OrderCreatedEvent.Line line, Long orderId) {
        return null;
    }
}
