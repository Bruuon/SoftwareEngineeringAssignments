package elm.coupon.port;

/** 红包服务通过这个接口查询顾客是否下过单，交易服务负责查询订单库。 */
public interface CustomerActivityPort {

    /** 该顾客是否下过至少一单 */
    boolean hasOrders(Long userId);
}
