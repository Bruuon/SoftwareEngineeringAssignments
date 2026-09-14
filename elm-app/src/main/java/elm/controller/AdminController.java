package elm.controller;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.dto.AdminReviewDTO;
import elm.dto.MerchantResponseDTO;
import elm.dto.ShopResponseDTO;
import elm.service.MerchantService;
import elm.service.ShopService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    @Autowired
    private MerchantService merchantService;

    @Autowired
    private ShopService shopService;

    /**
     * 查询全部商家（供管理员审核列表用）
     * GET /api/v1/admin/merchants
     */
    @GetMapping("/merchants")
    public ResponseEntity<Result<List<MerchantResponseDTO>>> listMerchants() {
        checkAdmin();
        return ResponseEntity.ok(Result.success(merchantService.listAll()));
    }

    /**
     * 管理员审核商家
     * POST /api/v1/admin/merchants/{merchantId}
     */
    @PostMapping("/merchants/{merchantId}")
    public ResponseEntity<Result<Object>> auditMerchant(
            @PathVariable Long merchantId,
            @RequestBody AdminReviewDTO dto) {
        checkAdmin();
        merchantService.auditMerchant(merchantId, dto.getStatus(), dto.getReason());
        return ResponseEntity.ok(Result.success(null, "审核成功"));
    }

    /**
     * 查询全部店铺（供管理员审核列表用）
     * GET /api/v1/admin/shops
     */
    @GetMapping("/shops")
    public ResponseEntity<Result<List<ShopResponseDTO>>> listShops() {
        checkAdmin();
        return ResponseEntity.ok(Result.success(shopService.listAll()));
    }

    /**
     * 管理员审核店铺
     * POST /api/v1/admin/shops/{shopId}
     */
    @PostMapping("/shops/{shopId}")
    public ResponseEntity<Result<Object>> auditShop(
            @PathVariable Long shopId,
            @RequestBody AdminReviewDTO dto) {
        checkAdmin();
        shopService.auditShop(shopId, dto.getStatus(), dto.getReason());
        return ResponseEntity.ok(Result.success(null, "审核成功"));
    }

    private void checkAdmin() {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.ADMIN) {
            throw new ForbiddenException("仅管理员可操作");
        }
    }
}