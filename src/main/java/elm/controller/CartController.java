package elm.controller;

import elm.dto.AddCartItemDTO;
import elm.dto.UpdateCartItemDTO;
import elm.service.CartService;
import elm.vo.CartItemVO;
import elm.vo.CartShopGroupVO;
import elm.common.Result;
import org.springframework.beans.factory.annotation.Autowired;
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

    @PostMapping
    public ResponseEntity<Result<CartItemVO>> addItem(@RequestBody AddCartItemDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @GetMapping
    public ResponseEntity<Result<List<CartShopGroupVO>>> list() {
        throw new UnsupportedOperationException("待实现");
    }

    @PatchMapping("/{id}")
    public ResponseEntity<Result<Object>> updateQuantity(@PathVariable Long id,
                                                         @RequestBody UpdateCartItemDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> removeItem(@PathVariable Long id) {
        throw new UnsupportedOperationException("待实现");
    }

    @DeleteMapping
    public ResponseEntity<Void> clear(@RequestParam(required = false) Long shopId) {
        throw new UnsupportedOperationException("待实现");
    }
}
