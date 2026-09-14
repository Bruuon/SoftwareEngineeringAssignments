package elm.controller;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.PageResult;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.dto.OrderQuery;
import elm.service.OrderService;
import elm.vo.OrderVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/merchant")
public class MerchantOrderController {

    @Autowired
    private OrderService orderService;

    @GetMapping("/shops/{shopId}/orders")
    public ResponseEntity<Result<PageResult<OrderVO>>> list(
            @PathVariable Long shopId,
            OrderQuery query) {
        LoginUser loginUser = checkMerchant();
        return ResponseEntity.ok(Result.success(
                orderService.pageByShop(loginUser.getId(), shopId, query)
        ));
    }

    @PostMapping("/orders/{orderId}/dispatch")
    public ResponseEntity<Result<Object>> dispatch(@PathVariable Long orderId) {
        LoginUser loginUser = checkMerchant();
        orderService.dispatch(loginUser.getId(), orderId);
        return ResponseEntity.ok(Result.success(null, "已派送"));
    }

    @PostMapping("/orders/{orderId}/complete")
    public ResponseEntity<Result<Object>> complete(@PathVariable Long orderId) {
        LoginUser loginUser = checkMerchant();
        orderService.complete(loginUser.getId(), orderId);
        return ResponseEntity.ok(Result.success(null, "已完成"));
    }

    private LoginUser checkMerchant() {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可操作");
        }
        return loginUser;
    }
}