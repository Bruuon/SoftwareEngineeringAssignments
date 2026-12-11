package elm.api.client;

import elm.api.dto.CouponEvaluationDTO;
import elm.api.dto.CouponOptionDTO;
import elm.api.dto.OrderSnapshotDTO;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "elm-coupon-service")
public interface CouponClient {

    @PostMapping("/internal/coupon/options")
    List<CouponOptionDTO> listOptions(@RequestBody OrderSnapshotDTO order);

    @PostMapping("/internal/coupon/coupons/{code}/evaluation")
    CouponEvaluationDTO evaluate(
            @PathVariable("code") String code, @RequestBody OrderSnapshotDTO order);

    @PostMapping("/internal/coupon/coupons/{code}/usage")
    long use(
            @PathVariable("code") String code,
            @RequestBody OrderSnapshotDTO order,
            @RequestParam("orderId") Long orderId);

    @PostMapping("/internal/coupon/coupons/{code}/release")
    void release(@PathVariable("code") String code, @RequestParam("orderId") Long orderId);

    @PostMapping("/internal/coupon/coupons/{code}/refund-release")
    boolean releaseAfterRefund(@PathVariable("code") String code, @RequestParam("orderId") Long orderId);
}
