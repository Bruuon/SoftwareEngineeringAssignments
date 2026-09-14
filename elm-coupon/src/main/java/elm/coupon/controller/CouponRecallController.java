package elm.coupon.controller;

import elm.common.Result;
import elm.coupon.service.CouponRecallService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 手动触发一次过期召回（管理员）。定时任务凌晨才跑，运营验收时用这个。
 *   POST /api/v1/coupon-recalls  → { recalled: n }
 */
@RestController
@RequestMapping("/api/v1/coupon-recalls")
public class CouponRecallController {

    @Autowired
    private CouponRecallService recallService;

    @PostMapping
    public ResponseEntity<Result<Map<String, Integer>>> trigger() {
        throw new UnsupportedOperationException("待实现");
    }
}
