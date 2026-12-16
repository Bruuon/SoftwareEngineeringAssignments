package elm.trade.service;

import elm.common.event.OrderCreatedEvent;

/**
 * 下单后、落库前的订单快照缓存。
 *
 * <p>MQ 消费有毫秒级延迟，顾客下单后立即跳转详情时数据库里可能还没有这单。
 * 快照让详情接口在这个窗口内也能返回订单，而不是 404。
 */
public interface OrderPendingStore {

    record PendingOrder(String shopName, OrderCreatedEvent event) {}

    void save(OrderCreatedEvent event, String shopName);

    PendingOrder find(Long orderId);

    void remove(Long orderId);

    /** 标记订单已取消。消费者看到标记后不再落库，改为补偿。 */
    void markCancelled(String orderNo);

    boolean isCancelled(String orderNo);

    void clearCancelled(String orderNo);
}
