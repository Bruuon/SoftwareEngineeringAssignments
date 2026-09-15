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
     * POST /api/v1/admin/merchants/{merchantId}/review
     *
     * 审核是状态变更而非创建资源，用动作型子资源表达意图，
     * 不对资源本身 POST。
     */
    @PostMapping("/merchants/{merchantId}/review")
    public ResponseEntity<Result<Object>> auditMerchant(
            @PathVariable Long merchantId,
            @RequestBody AdminReviewDTO dto) {
        checkAdmin();
        merchantService.auditMerchant(merchantId, dto.getStatus(), dto.getReason());
        return ResponseEntity.ok(Result.success(null, "审核成功"));
    }

    /**
     * 管理员停用商家账号
     * POST /api/v1/admin/merchants/{merchantId}/disable
     */
    @PostMapping("/merchants/{merchantId}/disable")
    public ResponseEntity<Result<Object>> disableMerchant(@PathVariable Long merchantId) {
        checkAdmin();
        merchantService.disableMerchant(merchantId);
        return ResponseEntity.ok(Result.success(null, "已停用"));
    }

    /**
     * 管理员启用商家账号
     * POST /api/v1/admin/merchants/{merchantId}/enable
     */
    @PostMapping("/merchants/{merchantId}/enable")
    public ResponseEntity<Result<Object>> enableMerchant(@PathVariable Long merchantId) {
        checkAdmin();
        merchantService.enableMerchant(merchantId);
        return ResponseEntity.ok(Result.success(null, "已启用"));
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
     * POST /api/v1/admin/shops/{shopId}/review
     */
    @PostMapping("/shops/{shopId}/review")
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