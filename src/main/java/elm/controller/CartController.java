package elm.controller;

import elm.dto.AddCartItemDTO;
import elm.dto.UpdateCartItemDTO;
import elm.service.CartService;
import elm.vo.CartItemVO;
import elm.vo.CartShopGroupVO;
import elm.common.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 购物车接口。
 *
 * 资源是「购物车条目」，URI 一律用名词复数：
 *   POST   /api/v1/cart/items            加入购物车
 *   GET    /api/v1/cart/items            查看购物车（按店铺分组）
 *   PATCH  /api/v1/cart/items/{id}       修改数量
 *   DELETE /api/v1/cart/items/{id}       删除单个条目
 *   DELETE /api/v1/cart/items?shopId=    清空（不传 shopId 清全车）
 *
 * 删除单项与清空集合共用前缀、靠有无路径参数区分，是标准 REST 用法；
 * 清空接口的 shopId 是过滤条件而非资源标识，走 Query 参数。
 *
 * 本类不做登录校验——那是 LoginCheckFilter 的职责，请求到这里时
 * 身份已在 BaseContext 中，Service 直接读取即可。
 */
@RestController
@RequestMapping("/api/v1/cart/items")
public class CartController {

    @Autowired
    private CartService cartService;

    /** 加入购物车。新建资源，返回 201 */
    @PostMapping
    public ResponseEntity<Result<CartItemVO>> addItem(@RequestBody AddCartItemDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Result.success(cartService.addItem(dto)));
    }

    /** 查看购物车，按店铺分组。空车返回空数组而不是 null */
    @GetMapping
    public ResponseEntity<Result<List<CartShopGroupVO>>> list() {
        return ResponseEntity.ok(Result.success(cartService.listGrouped()));
    }

    /** 修改数量。局部更新用 PATCH，数量为 0 时 Service 会删除该行 */
    @PatchMapping("/{id}")
    public ResponseEntity<Result<Object>> updateQuantity(@PathVariable Long id,
                                                         @RequestBody UpdateCartItemDTO dto) {
        cartService.updateQuantity(id, dto.getQuantity());
        return ResponseEntity.ok(Result.success(null, "修改成功"));
    }

    /** 删除单个条目。204 的语义是「没有内容」，不返回响应体 */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> removeItem(@PathVariable Long id) {
        cartService.removeItem(id);
        return ResponseEntity.noContent().build();
    }

    /** 清空购物车。shopId 是过滤条件不是资源标识，走 Query 参数；不传则清全车 */
    @DeleteMapping
    public ResponseEntity<Void> clear(@RequestParam(required = false) Long shopId) {
        cartService.clear(shopId);
        return ResponseEntity.noContent().build();
    }
}
