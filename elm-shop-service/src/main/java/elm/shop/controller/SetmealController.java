package elm.shop.controller;

import elm.common.LoginUser;
import elm.common.PageResult;
import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.shop.dto.CreateSetmealDTO;
import elm.shop.dto.SetmealResponseDTO;
import elm.shop.dto.UpdateSetmealDTO;
import elm.shop.service.SetmealService;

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

/**
 * 套餐接口，路径风格与商品保持一致：
 *
 *   GET    /api/v1/shops/{shopId}/setmeals            列表（顾客只见上架，商家见本店全部）
 *   GET    /api/v1/setmeals/{id}                      详情（含菜品）
 *   POST   /api/v1/merchant/shops/{shopId}/setmeals   新建
 *   PATCH  /api/v1/merchant/setmeals/{id}             修改（含上下架）
 *   DELETE /api/v1/merchant/setmeals/{id}             删除（逻辑）
 */
@RestController
@RequiredArgsConstructor
public class SetmealController {

    private final SetmealService setmealService;

    @GetMapping("/api/v1/shops/{shopId}/setmeals")
    public ResponseEntity<Result<PageResult<SetmealResponseDTO>>> list(
            @PathVariable Long shopId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        LoginUser user = UserContext.getCurrentUser();
        boolean merchant = user != null && user.getRole() == UserRole.MERCHANT;
        return ResponseEntity.ok(
                Result.success(setmealService.listSetmeals(shopId, merchant, page, pageSize)));
    }

    @GetMapping("/api/v1/setmeals/{id}")
    public ResponseEntity<Result<SetmealResponseDTO>> get(@PathVariable Long id) {
        return ResponseEntity.ok(Result.success(setmealService.getSetmeal(id)));
    }

    @PostMapping("/api/v1/merchant/shops/{shopId}/setmeals")
    public ResponseEntity<Result<SetmealResponseDTO>> create(
            @PathVariable Long shopId, @RequestBody CreateSetmealDTO dto) {
        Long merchantId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可管理套餐");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Result.success(setmealService.createSetmeal(merchantId, shopId, dto)));
    }

    @PatchMapping("/api/v1/merchant/setmeals/{id}")
    public ResponseEntity<Result<SetmealResponseDTO>> update(
            @PathVariable Long id, @RequestBody UpdateSetmealDTO dto) {
        Long merchantId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可管理套餐");
        return ResponseEntity.ok(Result.success(setmealService.updateSetmeal(merchantId, id, dto)));
    }

    @DeleteMapping("/api/v1/merchant/setmeals/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        Long merchantId = UserContext.requireRole(UserRole.MERCHANT, "仅商家可管理套餐");
        setmealService.deleteSetmeal(merchantId, id);
        return ResponseEntity.noContent().build();
    }
}
