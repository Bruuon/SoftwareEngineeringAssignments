package elm.shop.controller;

import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.shop.dto.AdminReviewDTO;
import elm.shop.dto.ShopResponseDTO;
import elm.shop.service.ShopService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminShopController {

    private final ShopService shopService;

    /**
     * 查询全部店铺（供管理员审核列表用）
     * GET /api/v1/admin/shops
     */
    @GetMapping("/shops")
    public ResponseEntity<Result<List<ShopResponseDTO>>> listShops() {
        UserContext.requireRole(UserRole.ADMIN, "仅管理员可操作");
        return ResponseEntity.ok(Result.success(shopService.listAll()));
    }

    /**
     * 管理员审核店铺
     * POST /api/v1/admin/shops/{shopId}/review
     */
    @PostMapping("/shops/{shopId}/review")
    public ResponseEntity<Result<Object>> auditShop(
            @PathVariable Long shopId, @RequestBody AdminReviewDTO dto) {
        UserContext.requireRole(UserRole.ADMIN, "仅管理员可操作");
        shopService.auditShop(shopId, dto.getStatus(), dto.getReason());
        return ResponseEntity.ok(Result.success(null, "审核成功"));
    }
}
