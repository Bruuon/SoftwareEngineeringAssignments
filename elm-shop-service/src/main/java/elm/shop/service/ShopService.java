package elm.shop.service;

import elm.shop.dto.ShopCreateDTO;
import elm.shop.dto.ShopResponseDTO;
import elm.shop.dto.ShopUpdateDTO;
import elm.shop.entity.Shop;

import java.util.List;

public interface ShopService {

    /**
     * 商家创建店铺
     */
    Long createShop(ShopCreateDTO dto, Long merchantId);

    /**
     * 修改店铺信息
     */
    void updateShop(ShopUpdateDTO dto, Long shopId, Long merchantId);

    /**
     * 临时闭店
     */
    void closeShop(Long shopId, Long merchantId);

    /**
     * 恢复营业
     */
    void openShop(Long shopId, Long merchantId);

    /**
     * 商家店铺列表
     */
    List<ShopResponseDTO> getShopList(Long merchantId);

    /**
     * 查询全部店铺（供管理员审核列表用）
     */
    List<ShopResponseDTO> listAll();

    /**
     * 管理员审核店铺
     */
    void auditShop(Long shopId, Integer status, String reason);

    Shop getById(Long shopId);

    /** 校验店铺归属。缺少编号、店铺不存在和无权限分别抛出对应的业务异常。 */
    void assertOwnedBy(Long shopId, Long merchantId);

    /**
     * 获取商家名下的店铺（归属校验 + 返回店铺实体）
     */
    Shop getOwnedShop(Long shopId, Long merchantId);

    /**
     * 校验店铺是否可下单（营业中 + 启用）
     */
    void assertShopAvailable(Long shopId);

    /**
     * 判断店铺当前是否可下单，不抛异常。
     *
     * 与 assertShopAvailable 共用同一条规则，只是返回形态不同：
     * 需要拦截时用 assert 版本，需要打标（如购物车列表逐店标记能否结算）时用本方法——
     * 一家店打烊不应该让整个购物车接口失败。
     */
    boolean isAvailable(Long shopId);
}
