package elm.coupon.port;

/** 红包服务通过这个接口查询店铺归属，店铺服务负责查询店铺库。 */
public interface ShopOwnershipPort {

    boolean ownsShop(Long merchantId, Long shopId);
}
