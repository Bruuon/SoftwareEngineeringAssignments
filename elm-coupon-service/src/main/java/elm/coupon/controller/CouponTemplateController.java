package elm.coupon.controller;

import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.common.exception.ParamException;
import elm.coupon.constant.TemplateStatus;
import elm.coupon.dto.CreateTemplateDTO;
import elm.coupon.dto.TemplateStatusDTO;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.port.ShopOwnershipPort;
import elm.coupon.service.CouponTemplateService;
import elm.coupon.vo.ClaimableCouponTemplateVO;
import elm.coupon.vo.CouponTemplateVO;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 红包模板（运营后台）。
 *
 * <p>POST /api/v1/coupon-templates 新建（草稿） GET /api/v1/coupon-templates?status= 运营列表 GET
 * /api/v1/coupon-templates/claimable?shopId= 领券中心（任意登录用户；带 shopId 为店铺页） GET
 * /api/v1/coupon-templates/{id} 详情 PUT /api/v1/coupon-templates/{id}/status 上线 / 暂停 / 结束
 *
 * <p>状态变更用 PUT 到子资源而不是动词 URI：它是幂等的状态赋值。 平台管理员可以操作任何模板；商家只能操作 shopId 是自己店铺的专属券（CR-8）；顾客一律 403。
 */
@RestController
@RequestMapping("/api/v1/coupon-templates")
@RequiredArgsConstructor
public class CouponTemplateController {

    private final CouponTemplateService templateService;

    private final ShopOwnershipPort ownershipPort;

    @PostMapping
    public ResponseEntity<Result<CouponTemplateVO>> create(@RequestBody CreateTemplateDTO dto) {
        requireAdminOrShopOwner(dto.getShopId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Result.success(CouponTemplateVO.from(templateService.create(dto))));
    }

    @GetMapping
    public ResponseEntity<Result<List<CouponTemplateVO>>> list(
            @RequestParam(name = "status", required = false) Integer status,
            @RequestParam(name = "shopId", required = false) Long shopId) {
        requireAdminOrShopOwner(shopId);
        List<CouponTemplateVO> templates =
                templateService.list(status, shopId).stream().map(CouponTemplateVO::from).toList();
        return ResponseEntity.ok(Result.success(templates));
    }

    /** 顾客能看到的只有"生效中且有余量"，不做角色限制；带 shopId 则是店铺页的"本店可领" */
    @GetMapping("/claimable")
    public ResponseEntity<Result<List<ClaimableCouponTemplateVO>>> listClaimable(
            @RequestParam(name = "shopId", required = false) Long shopId) {
        return ResponseEntity.ok(Result.success(templateService.listClaimable(shopId)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Result<CouponTemplateVO>> get(@PathVariable("id") Long id) {
        CouponTemplate template = templateService.getById(id);
        requireAdminOrShopOwner(template.getShopId());
        return ResponseEntity.ok(Result.success(CouponTemplateVO.from(template)));
    }

    /** 目标状态决定动作：1 上线、2 暂停、3 结束。非法流转由 Service 抛 409 */
    @PutMapping("/{id}/status")
    public ResponseEntity<Result<Object>> changeStatus(
            @PathVariable("id") Long id, @RequestBody TemplateStatusDTO dto) {
        requireAdminOrOwnerOf(id);
        if (dto.getStatus() == null) {
            throw new ParamException("status 不能为空");
        }
        switch (dto.getStatus()) {
            case TemplateStatus.ACTIVE:
                templateService.activate(id);
                break;
            case TemplateStatus.PAUSED:
                templateService.pause(id);
                break;
            case TemplateStatus.ENDED:
                templateService.end(id);
                break;
            default:
                throw new ParamException("status 只能是 1（上线）、2（暂停）、3（结束）");
        }
        return ResponseEntity.ok(Result.success(null, "状态已更新"));
    }

    /** 已有模板：管理员直接放行，商家要先查出模板看 shopId 是不是自己的 */
    private void requireAdminOrOwnerOf(Long templateId) {
        if (UserContext.hasRole(UserRole.ADMIN)) {
            return;
        }
        requireAdminOrShopOwner(templateService.getById(templateId).getShopId());
    }

    /** 管理员放行；商家只在 shopId 是自己店铺时放行（平台券 shopId 为空，商家碰不到） */
    private void requireAdminOrShopOwner(Long shopId) {
        if (UserContext.hasRole(UserRole.ADMIN)) {
            return;
        }
        if (UserContext.hasRole(UserRole.MERCHANT)
                && shopId != null
                && ownershipPort.ownsShop(UserContext.getCurrentId(), shopId)) {
            return;
        }
        throw new ForbiddenException("仅平台管理员或店铺所属商家可管理红包模板");
    }
}
