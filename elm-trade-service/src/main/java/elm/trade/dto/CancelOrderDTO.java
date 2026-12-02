package elm.trade.dto;

import lombok.Data;

/** 顾客取消订单的请求体（CR-9），原因可选 */
@Data
public class CancelOrderDTO {
    private String reason;
}
