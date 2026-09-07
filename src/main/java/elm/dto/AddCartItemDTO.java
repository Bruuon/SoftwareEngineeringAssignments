package elm.dto;

import lombok.Data;

/**
 * 加入购物车入参。
 *
 * 不带 userId：身份一律取自登录态，请求体里传了也忽略，防止伪造他人购物车。
 * 不带 shopId：店铺归属由商品反查得出，客户端说了不算。
 * 不带 quantity：加购语义是「加一件」，首次为 1，重复加购累加 1。
 */
@Data
public class AddCartItemDTO {

    /** 见 ItemType：1菜品，2套餐 */
    private Integer itemType;

    private Long dishId;

    private Long setmealId;

    /** 菜品口味，套餐为 null */
    private String dishFlavor;
}
