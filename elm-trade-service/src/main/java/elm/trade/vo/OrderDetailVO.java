package elm.trade.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/** 订单详情 = 订单本身 + 明细列表。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrderDetailVO extends OrderVO {

    private List<OrderItemVO> details;
}
