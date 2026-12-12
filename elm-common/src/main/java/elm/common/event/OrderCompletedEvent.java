package elm.common.event;

/**
 * 订单完成事件。
 *
 * <p>交易服务在订单完成事务提交后发出，积分服务据此按规则发放积分。 交易服务只需要声明"订单完成了"，不需要知道积分规则，也不需要等待积分写入。
 */
public class OrderCompletedEvent {

    public static final String TOPIC = "elm-order-completed";

    private String orderNo;

    private Long userId;

    /** 参与积分计算的商品金额，单位分 */
    private Long amountCents;
    private String completedAt;

    public OrderCompletedEvent() {}

    public OrderCompletedEvent(String orderNo, Long userId, Long amountCents) {
        this.orderNo = orderNo;
        this.userId = userId;
        this.amountCents = amountCents;
    }

    public OrderCompletedEvent(String orderNo, Long userId, Long amountCents, String completedAt) {
        this(orderNo, userId, amountCents);
        this.completedAt = completedAt;
    }

    public String getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(String completedAt) {
        this.completedAt = completedAt;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getAmountCents() {
        return amountCents;
    }

    public void setAmountCents(Long amountCents) {
        this.amountCents = amountCents;
    }
}
