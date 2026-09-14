package elm.coupon.controller;

import elm.common.Result;
import elm.common.exception.ParamException;
import elm.coupon.entity.Coupon;
import elm.coupon.dto.ClaimDTO;
import elm.coupon.service.CouponGrantService;
import elm.coupon.service.CouponQueryService;
import elm.coupon.service.CouponTemplateService;
import elm.coupon.vo.CouponVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 我的红包（顾客端）。
 *
 *   POST /api/v1/coupons/claims           领取一张（body: templateId, requestId）
 *   GET  /api/v1/coupons?tab=unused       我的红包，tab = unused / used / expired
 *
 * 领取是"创建一次领取记录"，所以是 POST 到 claims 子资源，而不是动词 URI。
 */
@RestController
@RequestMapping("/api/v1/coupons")
public class CouponController {

    @Autowired
    private CouponGrantService grantService;

    @Autowired
    private CouponQueryService queryService;

    @Autowired
    private CouponTemplateService templateService;

    @PostMapping("/claims")
    public ResponseEntity<Result<CouponVO>> claim(@RequestBody ClaimDTO dto) {
        if (dto.getTemplateId() == null) {
            throw new ParamException("templateId 不能为空");
        }
        // 客户端没带幂等键就补一个：这次能领，但网络重试就不再幂等，前端应当自己带
        String requestId = dto.getRequestId() == null || dto.getRequestId().trim().isEmpty()
                ? UUID.randomUUID().toString()
                : dto.getRequestId().trim();
        Coupon coupon = grantService.claim(dto.getTemplateId(), requestId);
        CouponVO vo = CouponVO.from(coupon, templateService.getById(dto.getTemplateId()), LocalDateTime.now());
        return ResponseEntity.status(HttpStatus.CREATED).body(Result.success(vo));
    }

    @GetMapping
    public ResponseEntity<Result<List<CouponVO>>> listMine(@RequestParam(required = false) String tab) {
        return ResponseEntity.ok(Result.success(queryService.listMine(tab)));
    }
}
