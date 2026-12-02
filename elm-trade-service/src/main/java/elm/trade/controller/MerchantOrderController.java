package elm.trade.controller;

import elm.common.PageResult;
import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.trade.dto.OrderQuery;
import elm.trade.service.OrderService;
import elm.trade.vo.OrderVO;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/merchant")
@RequiredArgsConstructor
public class MerchantOrderController {

    private final OrderService orderService;

    @GetMapping("/shops/{shopId}/orders")
    public ResponseEntity<Result<PageResult<OrderVO>>> list(
            @PathVariable("shopId") Long shopId, OrderQuery query) {
        Long merchantId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可操作");
        return ResponseEntity.ok(
                Result.success(orderService.pageByShop(merchantId, shopId, query)));
    }

    @PostMapping("/orders/{orderId}/dispatch")
    public ResponseEntity<Result<Object>> dispatch(@PathVariable("orderId") Long orderId) {
        Long merchantId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可操作");
        orderService.dispatch(merchantId, orderId);
        return ResponseEntity.ok(Result.success(null, "已派送"));
    }

    @PostMapping("/orders/{orderId}/complete")
    public ResponseEntity<Result<Object>> complete(@PathVariable("orderId") Long orderId) {
        Long merchantId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可操作");
        orderService.complete(merchantId, orderId);
        return ResponseEntity.ok(Result.success(null, "已完成"));
    }
}
