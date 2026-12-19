package elm.trade.controller;

import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.trade.service.impl.MerchantAnalyticsService;
import elm.trade.vo.MerchantAnalyticsVO;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/merchant")
@RequiredArgsConstructor
public class MerchantAnalyticsController {

    private final MerchantAnalyticsService analyticsService;

    @GetMapping("/shops/{shopId}/analytics")
    public ResponseEntity<Result<MerchantAnalyticsVO>> analytics(
            @PathVariable("shopId") Long shopId,
            @RequestParam(value = "days", required = false, defaultValue = "7") Integer days) {
        Long merchantId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可查看经营看板");
        return ResponseEntity.ok(
                Result.success(analyticsService.summarize(merchantId, shopId, days)));
    }
}
