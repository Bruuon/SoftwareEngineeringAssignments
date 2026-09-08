package elm.common;

/**
 * 购物车条目与订单明细的商品类型。
 * 对应 shopping_cart_items.item_type / order_details.item_type。
 */
public final class ItemType {

    /** 单品菜品 */
    public static final int DISH = 1;

    /** 套餐 */
    public static final int SETMEAL = 2;

    private ItemType() {
    }
}
