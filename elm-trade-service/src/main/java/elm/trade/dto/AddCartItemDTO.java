package elm.trade.dto;

import lombok.Data;

/**
 * 加入购物车入参。
 *
 * <p>不带 userId：身份一律取自登录态，请求体里传了也忽略，防止伪造他人购物车。 不带 shopId：店铺归属由商品反查得出，客户端说了不算。 quantity 为本次加入的份数，缺省为
 * 1；同店同商品已存在时累加。
 */
@Data
public class AddCartItemDTO {

    /** 见 ItemType：1菜品，2套餐 */
    private Integer itemType;

    /** 菜品 id。SRS 接口表用 productId 命名，与商品模块的对外口径一致 */
    private Long productId;

    private Long setmealId;

    /** 本次加入的份数，缺省 1 */
    private Integer quantity;

    /** 菜品口味，套餐为 null */
    private String dishFlavor;
}
