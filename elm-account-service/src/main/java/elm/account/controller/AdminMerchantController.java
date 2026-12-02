package elm.account.controller;

import elm.account.dto.AdminReviewDTO;
import elm.account.dto.MerchantResponseDTO;
import elm.account.service.MerchantService;
import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/admin")
public class AdminMerchantController {

    private final MerchantService merchantService;

    /** 查询全部商家（供管理员审核列表用） GET /api/v1/admin/merchants */
    @GetMapping("/merchants")
    public ResponseEntity<Result<List<MerchantResponseDTO>>> listMerchants() {
        UserContext.requireRole(UserRole.ADMIN, "仅管理员可操作");
        return ResponseEntity.ok(Result.success(merchantService.listAll()));
    }

    /**
     * 管理员审核商家 POST /api/v1/admin/merchants/{merchantId}/review
     *
     * <p>审核是状态变更而非创建资源，用动作型子资源表达意图， 不对资源本身 POST。
     */
    @PostMapping("/merchants/{merchantId}/review")
    public ResponseEntity<Result<Object>> auditMerchant(
            @PathVariable("merchantId") Long merchantId, @RequestBody AdminReviewDTO dto) {
        UserContext.requireRole(UserRole.ADMIN, "仅管理员可操作");
        merchantService.auditMerchant(merchantId, dto.getStatus(), dto.getReason());
        return ResponseEntity.ok(Result.success(null, "审核成功"));
    }

    /** 管理员停用商家账号 POST /api/v1/admin/merchants/{merchantId}/disable */
    @PostMapping("/merchants/{merchantId}/disable")
    public ResponseEntity<Result<Object>> disableMerchant(
            @PathVariable("merchantId") Long merchantId) {
        UserContext.requireRole(UserRole.ADMIN, "仅管理员可操作");
        merchantService.disableMerchant(merchantId);
        return ResponseEntity.ok(Result.success(null, "已停用"));
    }

    /** 管理员启用商家账号 POST /api/v1/admin/merchants/{merchantId}/enable */
    @PostMapping("/merchants/{merchantId}/enable")
    public ResponseEntity<Result<Object>> enableMerchant(
            @PathVariable("merchantId") Long merchantId) {
        UserContext.requireRole(UserRole.ADMIN, "仅管理员可操作");
        merchantService.enableMerchant(merchantId);
        return ResponseEntity.ok(Result.success(null, "已启用"));
    }
}
