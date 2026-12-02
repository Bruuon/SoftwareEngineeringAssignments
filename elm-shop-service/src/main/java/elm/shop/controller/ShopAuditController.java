package elm.shop.controller;

import elm.common.PageResult;
import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.shop.dto.AdminReviewDTO;
import elm.shop.dto.ShopAuditListItemDTO;
import elm.shop.service.ShopAuditService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class ShopAuditController {

    private final ShopAuditService shopAuditService;

    /**
     * 管理员分页查询店铺修改申请
     * GET /api/v1/admin/shop-audits?status=0&page=1&pageSize=10
     */
    @GetMapping("/api/v1/admin/shop-audits")
    public ResponseEntity<Result<PageResult<ShopAuditListItemDTO>>> listAudits(
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize) {

        UserContext.requireRole(UserRole.ADMIN, "仅管理员可操作");

        return ResponseEntity.ok(
                Result.success(shopAuditService.listAudits(status, page, pageSize)));
    }

    /**
     * 管理员审核店铺修改申请
     * POST /api/v1/admin/shop-audits/{auditId}
     */
    @PostMapping("/api/v1/admin/shop-audits/{auditId}")
    public ResponseEntity<Result<Object>> audit(
            @PathVariable Long auditId, @RequestBody AdminReviewDTO dto) {

        UserContext.requireRole(UserRole.ADMIN, "仅管理员可操作");

        shopAuditService.audit(auditId, dto.getStatus(), dto.getReason());
        return ResponseEntity.ok(Result.success(null, "审核成功"));
    }
}
