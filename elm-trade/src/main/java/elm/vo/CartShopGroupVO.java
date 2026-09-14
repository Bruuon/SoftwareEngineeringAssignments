package elm.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 购物车按店铺分组后的一组。
 * 购物车允许跨店，前端按店铺分块展示、分块结算，所以列表以分组为单位返回。
 */
@Data
public class CartShopGroupVO {

    private Long shopId;

    private String shopName;

    /** 该店当前能否下单（审核、平台、营业三个状态皆通过） */
    private Boolean orderable;

    /** orderable 为 false 时的原因 */
    private String unorderableReason;

    /** 店铺起送价（元），前端据此提示"还差 X 元起送" */
    private BigDecimal minOrderAmount;

    /** 店铺配送费（元） */
    private BigDecimal deliveryFee;

    /** 本组小计，只累加 available 为 true 的条目 */
    private BigDecimal totalAmount;

    private List<CartItemVO> items;
}
