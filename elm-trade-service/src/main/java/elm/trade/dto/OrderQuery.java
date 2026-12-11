package elm.trade.dto;

import elm.common.PageQuery;
import elm.trade.domain.RefundStatus;

import lombok.Data;
import lombok.EqualsAndHashCode;

/** 订单列表查询条件。分页与过滤走 Query 参数。 status 与 shopId 为 null 表示不加该条件。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrderQuery extends PageQuery {

    /** 见 OrderStatus，取值 1~5；null 查全部 */
    private Integer status;

    /** 按店铺过滤；null 查全部 */
    private Long shopId;

    private RefundStatus refundStatus;

    private String orderNo;
}
