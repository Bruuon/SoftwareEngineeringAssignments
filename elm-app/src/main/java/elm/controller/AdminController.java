package elm.controller;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.dto.AdminReviewDTO;
import elm.service.MerchantService;
import elm.service.ShopService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    @Autowired
    private MerchantService merchantService;

    @Autowired
    private ShopService shopService;

    /**
     * 管理员审核商家
     * POST /api/v1/admin/merchants/{merchantId}
     */
    @PostMapping("/merchants/{merchantId}")
    public ResponseEntity<Result<Object>> auditMerchant(
            @PathVariable Long merchantId,
            @RequestBody AdminReviewDTO dto) {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.ADMIN) {
            throw new ForbiddenException("仅管理员可操作");
        }

        merchantService.auditMerchant(merchantId, dto.getStatus(), dto.getReason());
        return ResponseEntity.ok(Result.success(null, "审核成功"));
    }

    /**
     * 管理员审核店铺
     * POST /api/v1/admin/shops/{shopId}
     */
    @PostMapping("/shops/{shopId}")
    public ResponseEntity<Result<Object>> auditShop(
            @PathVariable Long shopId,
            @RequestBody AdminReviewDTO dto) {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.ADMIN) {
            throw new ForbiddenException("仅管理员可操作");
        }

        shopService.auditShop(shopId, dto.getStatus(), dto.getReason());
        return ResponseEntity.ok(Result.success(null, "审核成功"));
    }
}