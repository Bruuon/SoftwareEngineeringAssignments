package elm.controller;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.dto.CategoryResponseDTO;
import elm.dto.CreateCategoryDTO;
import elm.dto.UpdateCategoryDTO;
import elm.service.CategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class CategoryController {

    @Autowired
    private CategoryService categoryService;

    /**
     * 查询店铺下的分类列表
     * GET /api/v1/shops/{shopId}/categories?type=1
     */
    @GetMapping("/api/v1/shops/{shopId}/categories")
    public ResponseEntity<Result<List<CategoryResponseDTO>>> listByShopId(
            @PathVariable Long shopId,
            @RequestParam Integer type) {
        return ResponseEntity.ok(categoryService.listByShopId(shopId, type));
    }

    /**
     * 商家新增分类
     * POST /api/v1/merchant/shops/{shopId}/categories
     */
    @PostMapping("/api/v1/merchant/shops/{shopId}/categories")
    public ResponseEntity<Result<CategoryResponseDTO>> create(
            @PathVariable Long shopId,
            @RequestBody CreateCategoryDTO dto) {

        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可操作");
        }

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(categoryService.create(loginUser.getId(), shopId, dto));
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

        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可操作");
        }

        return ResponseEntity.ok(
                categoryService.updateCategory(loginUser.getId(), shopId, categoryId, dto)
        );
    }

    /**
     * 商家删除分类（逻辑删除）
     * DELETE /api/v1/merchant/shops/{shopId}/categories/{categoryId}
     */
    @DeleteMapping("/api/v1/merchant/shops/{shopId}/categories/{categoryId}")
    public ResponseEntity<Result<Object>> deleteCategory(
            @PathVariable Long shopId,
            @PathVariable Long categoryId) {

        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可操作");
        }

        categoryService.deleteCategory(loginUser.getId(), shopId, categoryId);
        return ResponseEntity.ok(Result.success(null, "删除成功"));
    }
}