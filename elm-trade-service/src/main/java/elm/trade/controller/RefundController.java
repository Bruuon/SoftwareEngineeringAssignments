package elm.trade.controller;

import elm.common.PageResult;
import elm.common.Result;
import elm.trade.domain.RefundReason;
import elm.trade.dto.RefundQuery;
import elm.trade.service.impl.RefundService;
import elm.trade.vo.RefundDetailVO;
import elm.trade.vo.RefundDetailVO.RefundSummaryVO;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class RefundController {
    private final RefundService refunds;

    public record Application(RefundReason category, String reason) {}
    public record Appeal(String reason) {}
    public record Review(Boolean approved, String reason) {}

    @PostMapping("/orders/{orderId}/refund")
    @ResponseStatus(HttpStatus.CREATED)
    public Result<Void> apply(@PathVariable Long orderId, @RequestBody Application application) {
        refunds.apply(orderId, application.category(), application.reason());
        return Result.success(null);
    }

    @GetMapping("/orders/{orderId}/refund")
    public Result<RefundDetailVO> forCustomer(@PathVariable Long orderId) {
        return Result.success(refunds.customerDetail(orderId));
    }

    @PostMapping("/orders/{orderId}/refund/withdraw")
    public Result<Void> withdraw(@PathVariable Long orderId) {
        refunds.withdraw(orderId);
        return Result.success(null);
    }

    @PostMapping("/orders/{orderId}/refund/appeal")
    public Result<Void> appeal(@PathVariable Long orderId, @RequestBody Appeal appeal) {
        refunds.appeal(orderId, appeal.reason());
        return Result.success(null);
    }

    @GetMapping("/merchant/orders/{orderId}/refund")
    public Result<RefundDetailVO> forMerchant(@PathVariable Long orderId) {
        return Result.success(refunds.merchantDetail(orderId));
    }

    @PostMapping("/merchant/orders/{orderId}/refund/review")
    public Result<Void> reviewByMerchant(@PathVariable Long orderId, @RequestBody Review review) {
        refunds.reviewByMerchant(orderId, review.approved(), review.reason());
        return Result.success(null);
    }

    @GetMapping("/admin/refunds")
    public Result<PageResult<RefundSummaryVO>> platformQueue(RefundQuery query) {
        return Result.success(refunds.platformQueue(query));
    }

    @GetMapping("/admin/refunds/{orderId}")
    public Result<RefundDetailVO> forPlatform(@PathVariable Long orderId) {
        return Result.success(refunds.platformDetail(orderId));
    }

    @PostMapping("/admin/refunds/{orderId}/review")
    public Result<Void> reviewByPlatform(@PathVariable Long orderId, @RequestBody Review review) {
        refunds.reviewByPlatform(orderId, review.approved(), review.reason());
        return Result.success(null);
    }
}
