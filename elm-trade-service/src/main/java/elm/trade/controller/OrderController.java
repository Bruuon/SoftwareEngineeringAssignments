package elm.trade.controller;

import elm.api.dto.CouponOptionDTO;
import elm.common.PageResult;
import elm.common.Result;
import elm.trade.dto.CancelOrderDTO;
import elm.trade.dto.CreateOrderDTO;
import elm.trade.dto.OrderQuery;
import elm.trade.service.OrderService;
import elm.trade.vo.OrderDetailVO;
import elm.trade.vo.OrderVO;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 顾客下单、查看订单、评估红包和取消订单。 */
@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    /** 下单。新建资源，返回 201 */
    @PostMapping
    public ResponseEntity<Result<OrderVO>> create(@RequestBody CreateOrderDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Result.success(orderService.create(dto)));
    }

    /** 我的订单列表。过滤与分页参数由 Spring 绑定到 OrderQuery，原样交给 Service */
    @GetMapping
    public ResponseEntity<Result<PageResult<OrderVO>>> list(OrderQuery query) {
        return ResponseEntity.ok(Result.success(orderService.pageByUser(query)));
    }

    /** 下单前红包评估。放在 orders 下而不是 coupons 下：评估依据是"即将下的这一单" */
    @GetMapping("/coupon-options")
    public ResponseEntity<Result<List<CouponOptionDTO>>> couponOptions(
            @RequestParam("shopId") Long shopId) {
        return ResponseEntity.ok(Result.success(orderService.couponOptions(shopId)));
    }

    /** 顾客取消订单（CR-9）。动作型子资源，请求体可省略 */
    @PostMapping("/{id}/cancel")
    public ResponseEntity<Result<Object>> cancel(
            @PathVariable("id") Long id, @RequestBody(required = false) CancelOrderDTO dto) {
        orderService.cancel(id, dto == null ? null : dto.getReason());
        return ResponseEntity.ok(Result.success(null, "订单已取消"));
    }

    @PostMapping("/{id}/confirm")
    public Result<Void> confirm(@PathVariable Long id) {
        orderService.confirm(id);
        return Result.success(null);
    }

    /** 订单详情，含明细。只能查自己的订单，越权由 Service 抛 403 */
    @GetMapping("/{id}")
    public ResponseEntity<Result<OrderDetailVO>> get(@PathVariable("id") Long id) {
        return ResponseEntity.ok(Result.success(orderService.getDetail(id)));
    }
}
