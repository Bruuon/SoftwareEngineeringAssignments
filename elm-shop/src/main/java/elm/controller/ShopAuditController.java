package elm.controller;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.PageResult;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.dto.ShopAuditListItemDTO;
import elm.service.ShopAuditService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class ShopAuditController {

    @Autowired
    private ShopAuditService shopAuditService;

    /**
     * 管理员分页查询店铺修改申请
     * GET /api/v1/admin/shop-audits?status=0&page=1&pageSize=10
     */
    @GetMapping("/api/v1/admin/shop-audits")
    public ResponseEntity<Result<PageResult<ShopAuditListItemDTO>>> listAudits(
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize) {

        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.ADMIN) {
            throw new ForbiddenException("仅管理员可操作");
        }

        return ResponseEntity.ok(Result.success(
                shopAuditService.listAudits(status, page, pageSize)
        ));
    }

    /**
     * 管理员审核店铺修改申请
     * POST /api/v1/admin/shop-audits/{auditId}
     */
    @PostMapping("/api/v1/admin/shop-audits/{auditId}")
    public ResponseEntity<Result<Object>> audit(
            @PathVariable Long auditId,
            @RequestBody AuditDTO dto) {

        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.ADMIN) {
            throw new ForbiddenException("仅管理员可操作");
        }

        shopAuditService.audit(auditId, dto.getStatus(), dto.getReason());
        return ResponseEntity.ok(Result.success(null, "审核成功"));
    }

    /**
     * 审核请求 DTO
     */
    @lombok.Data
    public static class AuditDTO {
        private Integer status;
        private String reason;
    }
}