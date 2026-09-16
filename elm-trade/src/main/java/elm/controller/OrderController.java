package elm.controller;

import elm.common.PageResult;
import elm.coupon.vo.CouponOptionVO;
import elm.common.Result;
import elm.dto.CancelOrderDTO;
import elm.dto.CreateOrderDTO;
import elm.dto.OrderQuery;
import elm.service.OrderService;
import elm.vo.OrderDetailVO;
import elm.vo.OrderVO;
import org.springframework.beans.factory.annotation.Autowired;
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

/**
 * 订单接口。
 *
 *   POST /api/v1/orders                                       下单
 *   GET  /api/v1/orders?status=&shopId=&page=&pageSize=       我的订单列表
 *   GET  /api/v1/orders/{id}                                  订单详情
 *   GET  /api/v1/orders/coupon-options?shopId=                下单前的可用红包评估
 *
 * 阶段一只做「创建、状态查询、列表」三项，不做取消订单——
 * 作业 §四 阶段一订单模块未列取消，留到第二周需求变更时再加。
 *
 * 分页与过滤走 Query 参数，不走路径；响应体的分页结构统一用 PageResult，
 * 与商品模块保持一致，前端只需适配一种形状。
 */
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    @Autowired
    private OrderService orderService;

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
    public ResponseEntity<Result<List<CouponOptionVO>>> couponOptions(@RequestParam Long shopId) {
        return ResponseEntity.ok(Result.success(orderService.couponOptions(shopId)));
    }

    /** 顾客取消订单（CR-9）。动作型子资源，请求体可省略 */
    @PostMapping("/{id}/cancel")
    public ResponseEntity<Result<Object>> cancel(@PathVariable Long id,
                                                 @RequestBody(required = false) CancelOrderDTO dto) {
        orderService.cancel(id, dto == null ? null : dto.getReason());
        return ResponseEntity.ok(Result.success(null, "订单已取消"));
    }

    /** 订单详情，含明细。只能查自己的订单，越权由 Service 抛 403 */
    @GetMapping("/{id}")
    public ResponseEntity<Result<OrderDetailVO>> get(@PathVariable Long id) {
        return ResponseEntity.ok(Result.success(orderService.getDetail(id)));
    }
}
