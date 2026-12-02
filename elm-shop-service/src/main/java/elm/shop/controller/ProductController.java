package elm.shop.controller;

import elm.common.LoginUser;
import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.shop.dto.CreateProductDTO;
import elm.shop.dto.ProductResponseDTO;
import elm.shop.dto.UpdateProductDTO;
import elm.shop.service.DishService;
import elm.shop.service.ShopOwnership;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProductController {

    private final DishService dishService;

    private final ShopOwnership ownership;

    @GetMapping("/api/v1/shops/{shopId}/products")
    public ResponseEntity<Result<PageResult<ProductResponseDTO>>> listProducts(
            @PathVariable Long shopId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {

        // 判断当前用户是不是这家店的商家：是 → 显示全部（含下架）；否则 → 只显示起售
        boolean isOwner = isShopOwner(shopId);

        return ResponseEntity.ok(
                Result.success(
                        dishService.listProducts(
                                shopId, categoryId, new PageQuery(page, pageSize), isOwner)));
    }

    @GetMapping("/api/v1/products/{productId}")
    public ResponseEntity<Result<ProductResponseDTO>> getProduct(@PathVariable Long productId) {
        return ResponseEntity.ok(Result.success(dishService.getProduct(productId)));
    }

    @PostMapping("/api/v1/merchant/shops/{shopId}/products")
    public ResponseEntity<Result<ProductResponseDTO>> createProduct(
            @PathVariable Long shopId, @RequestBody CreateProductDTO dto) {

        Long merchantId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可操作");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Result.success(dishService.createProduct(merchantId, shopId, dto)));
    }

    @PatchMapping("/api/v1/merchant/products/{productId}")
    public ResponseEntity<Result<ProductResponseDTO>> updateProduct(
            @PathVariable Long productId, @RequestBody UpdateProductDTO dto) {

        Long merchantId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可操作");
        return ResponseEntity.ok(
                Result.success(dishService.updateProduct(merchantId, productId, dto)));
    }

    /**
     * 判断当前登录用户是不是该店铺的商家。
     * 是商家且店铺归属该商家 → true；
     * 未登录、非商家、店铺不属于该商家 → false。
     */
    private boolean isShopOwner(Long shopId) {
        LoginUser loginUser = UserContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            return false;
        }
        return ownership.ownsShop(loginUser.getId(), shopId);
    }

    /**
     * 商家删除菜品（逻辑删除）
     * DELETE /api/v1/merchant/products/{productId}
     */
    @DeleteMapping("/api/v1/merchant/products/{productId}")
    public ResponseEntity<Result<Object>> deleteProduct(@PathVariable Long productId) {
        Long merchantId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可操作");
        dishService.deleteProduct(merchantId, productId);
        return ResponseEntity.ok(Result.success(null, "删除成功"));
    }
}
