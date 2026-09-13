package elm.dto;

import lombok.Data;

/**
 * 下单入参。
 *
 * shopId 必填：购物车允许跨店，一个订单只属于一家店，
 * 服务端只结算购物车里属于该 shopId 的行，其余留在车里。
 * 阶段一不接支付，不带 payMethod。
 */
@Data
public class CreateOrderDTO {

    private Long shopId;

    /** 收货地址 id。SRS 接口表命名为 addressId */
    private Long addressId;

    private String remark;

    /** 要使用的红包券码，可为空。一单只能用一张 */
    private String couponCode;
}
