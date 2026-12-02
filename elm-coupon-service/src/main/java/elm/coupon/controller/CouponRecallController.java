package elm.coupon.controller;

import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.coupon.service.CouponRecallService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Map;

/** 手动触发一次过期召回（管理员）。定时任务凌晨才跑，运营验收时用这个。 POST /api/v1/coupon-recalls → { recalled: n } */
@RestController
@RequestMapping("/api/v1/coupon-recalls")
@RequiredArgsConstructor
public class CouponRecallController {

    private final CouponRecallService recallService;

    @PostMapping
    public ResponseEntity<Result<Map<String, Integer>>> trigger() {
        UserContext.requireRole(UserRole.ADMIN, "仅平台管理员可触发召回");
        int recalled = recallService.recallExpiredNewcomers();
        return ResponseEntity.ok(Result.success(Collections.singletonMap("recalled", recalled)));
    }
}
