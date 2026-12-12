package elm.api.client;

import elm.api.dto.PointDeduction;
import elm.api.dto.PointDeductionResult;
import elm.api.dto.PointOrderRefund;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** 交易服务使用：下单抵扣与取消退回。积分发放走订单完成消息，不占用下单链路。 */
@FeignClient(name = "elm-point-service")
public interface PointClient {

    @PostMapping("/internal/points/deductions")
    PointDeductionResult deduct(@RequestBody PointDeduction deduction);

    @PostMapping("/internal/points/deductions/refund")
    void refund(@RequestBody PointOrderRefund refund);
}
