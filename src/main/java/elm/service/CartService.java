package elm.service;

import elm.dto.AddCartItemDTO;
import elm.entity.ShoppingCartItem;
import elm.vo.CartItemVO;
import elm.vo.CartShopGroupVO;

import java.util.List;

/**
 * 购物车服务。
 *
 * 购物车允许跨店：同一用户可同时持有多家店铺的商品，
 * 列表按店铺分组返回，结算与清空都以店铺为单位。
 *
 * 所有方法的用户身份均取自 BaseContext，不接受调用方传入 userId。
 */
public interface CartService {

    /** 单个条目的数量上限。防止一次下单几万份把库存和金额算爆 */
    int MAX_QUANTITY = 100;


    /**
     * 加入购物车。同店同商品已存在则数量加一，否则新建一行数量为一。
     * 店铺归属由商品反查得出。
     */
    CartItemVO addItem(AddCartItemDTO dto);

    /**
     * 查看购物车，按店铺分组，组内按加入时间升序。
     * 购物车为空时返回空列表而不是 null。
     */
    List<CartShopGroupVO> listGrouped();

    /**
     * 修改条目数量。quantity 为 0 表示移除该行。
     */
    void updateQuantity(Long itemId, Integer quantity);

    /**
     * 删除单个条目。
     */
    void removeItem(Long itemId);

    /**
     * 取当前用户在指定店铺的购物车原始行，按加入时间升序。供 M6 下单结算使用。
     * 订单模块通过本方法拿数据，不直接访问购物车的 Mapper，保持模块边界。
     */
    List<ShoppingCartItem> listByShop(Long shopId);

    /**
     * 清空购物车。shopId 为 null 时清空全部，否则只清该店铺的行。
     */
    void clear(Long shopId);
}
