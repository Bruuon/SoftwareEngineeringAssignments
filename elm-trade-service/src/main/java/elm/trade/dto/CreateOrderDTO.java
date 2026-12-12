package elm.trade.dto;

import lombok.Data;

/** 按指定店铺的购物车和收货地址创建订单。 */
@Data
public class CreateOrderDTO {

    private Long shopId;
    private Integer paymentMethod;

    /** 收货地址 id。SRS 接口表命名为 addressId */
    private Long addressId;

    private String remark;

    /** 要使用的红包券码，可为空。一单只能用一张 */
    private String couponCode;

    /** 请求使用的积分上限。未传或传 0 表示不使用积分。 */
    private Integer requestedPoints;
}
