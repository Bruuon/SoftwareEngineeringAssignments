package elm.trade.service;

import elm.trade.dto.AddCartItemDTO;
import elm.trade.entity.ShoppingCartItem;
import elm.trade.vo.CartItemVO;
import elm.trade.vo.CartShopGroupVO;

import java.util.List;

/**
 * 购物车服务。
 *
 * <p>购物车允许跨店：同一用户可同时持有多家店铺的商品， 列表按店铺分组返回，结算与清空都以店铺为单位。
 *
 * <p>所有方法的用户身份均取自 UserContext，不接受调用方传入 userId。
 */
public interface CartService {

    /** 单个条目的数量上限。防止一次下单几万份把库存和金额算爆 */
    int MAX_QUANTITY = 100;

    /** 加入购物车。同店同商品已存在则数量加一，否则新建一行数量为一。 店铺归属由商品反查得出。 */
    CartItemVO addItem(AddCartItemDTO dto);

    /** 查看购物车，按店铺分组，组内按加入时间升序。 购物车为空时返回空列表而不是 null。 */
    List<CartShopGroupVO> listGrouped();

    /** 修改条目数量。quantity 为 0 表示移除该行。 */
    void updateQuantity(Long itemId, Integer quantity);

    /** 删除单个条目。 */
    void removeItem(Long itemId);

    /** 取当前用户在指定店铺的购物车原始行，按加入时间升序。用于下单前评估红包。 */
    List<ShoppingCartItem> listByShop(Long shopId);

    /** 在下单事务内读取并锁住待结算条目。 */
    List<ShoppingCartItem> lockForCheckout(Long shopId);

    /** 清空购物车。shopId 为 null 时清空全部，否则只清该店铺的行。 */
    void clear(Long shopId);
}
