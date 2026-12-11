package elm.trade.dto;

import elm.common.PageQuery;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RefundQuery extends PageQuery {
    private Boolean pending;
    private String orderNo;
    private Long shopId;
}
