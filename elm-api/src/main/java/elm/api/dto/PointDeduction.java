package elm.api.dto;

/**
 * 下单时请求积分抵扣。金额一律使用分，避免跨服务传输小数。
 *
 * @param orderNo 订单号，同时作为积分消费的幂等键
 * @param userId 顾客ID
 * @param payableCents 抵扣前的应付金额（已扣红包），单位分
 * @param requestedPoints 顾客希望使用的积分，传 Integer.MAX_VALUE 表示尽量多用
 */
public record PointDeduction(
        String orderNo, long userId, long payableCents, int requestedPoints) {}
