package elm.shop.controller;

import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.shop.dto.CategoryResponseDTO;
import elm.shop.dto.CreateCategoryDTO;
import elm.shop.dto.UpdateCategoryDTO;
import elm.shop.service.CategoryService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    /**
     * 查询店铺下的分类列表
     * GET /api/v1/shops/{shopId}/categories?type=1
     */
    @GetMapping("/api/v1/shops/{shopId}/categories")
    public ResponseEntity<Result<List<CategoryResponseDTO>>> listByShopId(
            @PathVariable Long shopId, @RequestParam Integer type) {
        return ResponseEntity.ok(Result.success(categoryService.listByShopId(shopId, type)));
    }

    /**
     * 商家新增分类
     * POST /api/v1/merchant/shops/{shopId}/categories
     */
    @PostMapping("/api/v1/merchant/shops/{shopId}/categories")
    public ResponseEntity<Result<CategoryResponseDTO>> create(
            @PathVariable Long shopId, @RequestBody CreateCategoryDTO dto) {

        Long userId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可操作");

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Result.success(categoryService.create(userId, shopId, dto)));
    }

    /**
     * 商家修改分类
     * PATCH /api/v1/merchant/shops/{shopId}/categories/{categoryId}
     */
    @PatchMapping("/api/v1/merchant/shops/{shopId}/categories/{categoryId}")
    public ResponseEntity<Result<CategoryResponseDTO>> update(
            @PathVariable Long shopId,
            @PathVariable Long categoryId,
            @RequestBody UpdateCategoryDTO dto) {

        Long userId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可操作");

        return ResponseEntity.ok(
                Result.success(categoryService.updateCategory(userId, shopId, categoryId, dto)));
    }

    /**
     * 商家删除分类（逻辑删除）
     * DELETE /api/v1/merchant/shops/{shopId}/categories/{categoryId}
     */
    @DeleteMapping("/api/v1/merchant/shops/{shopId}/categories/{categoryId}")
    public ResponseEntity<Result<Object>> deleteCategory(
            @PathVariable Long shopId, @PathVariable Long categoryId) {

        Long userId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可操作");

        categoryService.deleteCategory(userId, shopId, categoryId);
        return ResponseEntity.ok(Result.success(null, "删除成功"));
    }
}
