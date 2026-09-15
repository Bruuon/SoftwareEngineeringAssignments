package elm.coupon.port;

/**
 * 红包模块需要知道的"这家店是不是这个商家的"，由店铺模块提供实现。
 * 商家只能配置自己店铺的专属券，权限判断要靠它。
 */
public interface ShopOwnershipPort {

    boolean ownsShop(Long merchantId, Long shopId);
}
