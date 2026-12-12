package elm.api.dto;

/** 取消订单时退回积分。orderNo 定位原消费流水，重复调用只退一次。 */
public record PointOrderRefund(String orderNo) {}
