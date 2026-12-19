package elm.trade.service;

import elm.trade.entity.OrderDetail;

import java.util.List;

/**
 * 下单库存预扣。
 *
 * <p>预扣发生在 Redis，用 Lua 脚本保证"检查 + 扣减"原子执行；消费者异步落库后再确认预扣，
 * 订单取消或消费失败时回补。目的是把最慢的 MySQL 写库从下单请求链路中剥离出去。
 */
public interface StockReservation {

    /**
     * 按明细预扣菜品库存。套餐不占库存。
     *
     * @return 预扣凭证；没有菜品时返回 null
     */
    String reserve(String orderNo, Long orderId, List<OrderDetail> details);

    /** 消费者落库成功后确认预扣，不再回补库存。 */
    void confirm(String reservationId);

    /** 订单取消或消费失败时回补预扣的库存。 */
    void release(String reservationId);

    /** 已落库订单取消时按明细直接回补 Redis 库存。 */
    void restore(List<OrderDetail> details);

    /** 超过约定时间仍未确认的预扣凭证。 */
    List<String> expiredReservationIds();

    String orderNoOf(String reservationId);

    Long orderIdOf(String reservationId);
}
