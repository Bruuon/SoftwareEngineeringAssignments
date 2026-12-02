package elm.trade.controller;

import elm.common.Result;
import elm.trade.dto.AddCartItemDTO;
import elm.trade.dto.UpdateCartItemDTO;
import elm.trade.service.CartService;
import elm.trade.vo.CartItemVO;
import elm.trade.vo.CartShopGroupVO;

import lombok.RequiredArgsConstructor;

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

/** 购物车的增删改查。列表按店铺分组，清空操作支持指定店铺。 */
@RestController
@RequestMapping("/api/v1/cart-items")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;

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
    public ResponseEntity<Result<Object>> updateQuantity(
            @PathVariable("id") Long id, @RequestBody UpdateCartItemDTO dto) {
        cartService.updateQuantity(id, dto.getQuantity());
        return ResponseEntity.ok(Result.success(null, "修改成功"));
    }

    /** 删除单个条目。204 的语义是「没有内容」，不返回响应体 */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> removeItem(@PathVariable("id") Long id) {
        cartService.removeItem(id);
        return ResponseEntity.noContent().build();
    }

    /** 清空购物车。shopId 是过滤条件不是资源标识，走 Query 参数；不传则清全车 */
    @DeleteMapping
    public ResponseEntity<Void> clear(
            @RequestParam(value = "shopId", required = false) Long shopId) {
        cartService.clear(shopId);
        return ResponseEntity.noContent().build();
    }
}
