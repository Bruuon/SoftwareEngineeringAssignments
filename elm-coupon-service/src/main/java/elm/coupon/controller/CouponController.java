package elm.coupon.controller;

import elm.common.Result;
import elm.common.exception.ParamException;
import elm.coupon.dto.ClaimDTO;
import elm.coupon.dto.InflateDTO;
import elm.coupon.entity.Coupon;
import elm.coupon.service.CouponGrantService;
import elm.coupon.service.CouponInflateService;
import elm.coupon.service.CouponQueryService;
import elm.coupon.service.CouponTemplateService;
import elm.coupon.vo.CouponVO;
import elm.coupon.vo.InflateResultVO;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
 * <p>POST /api/v1/coupons/claims 领取一张（body: templateId, requestId） GET /api/v1/coupons?tab=unused
 * 我的红包，tab = unused / used / expired POST /api/v1/coupons/{code}/inflations 膨胀一次（body:
 * requestId，必填）
 *
 * <p>领取是"创建一次领取记录"，所以是 POST 到 claims 子资源，而不是动词 URI。
 */
@RestController
@RequestMapping("/api/v1/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final CouponGrantService grantService;

    private final CouponQueryService queryService;

    private final CouponTemplateService templateService;

    private final CouponInflateService inflateService;
    private final java.time.Clock clock;

    @PostMapping("/claims")
    public ResponseEntity<Result<CouponVO>> claim(@RequestBody ClaimDTO dto) {
        if (dto.getTemplateId() == null) {
            throw new ParamException("templateId 不能为空");
        }
        // 客户端没带幂等键就补一个：这次能领，但网络重试就不再幂等，前端应当自己带
        String requestId =
                dto.getRequestId() == null || dto.getRequestId().trim().isEmpty()
                        ? UUID.randomUUID().toString()
                        : dto.getRequestId().trim();
        Coupon coupon = grantService.claim(dto.getTemplateId(), requestId);
        CouponVO vo =
                CouponVO.from(
                        coupon,
                        templateService.getById(dto.getTemplateId()),
                        LocalDateTime.now(clock));
        return ResponseEntity.status(HttpStatus.CREATED).body(Result.success(vo));
    }

    /** 膨胀是"创建一次膨胀记录"，POST 到 inflations 子资源 */
    @PostMapping("/{code}/inflations")
    public ResponseEntity<Result<InflateResultVO>> inflate(
            @PathVariable("code") String code, @RequestBody InflateDTO dto) {
        // 膨胀的幂等键不代补：连点五次只能膨一次是风控红线，必须由客户端保证同一次操作带同一个键
        if (dto.getRequestId() == null || dto.getRequestId().trim().isEmpty()) {
            throw new ParamException("requestId 不能为空");
        }
        return ResponseEntity.ok(
                Result.success(
                        inflateService.inflate(
                                code, dto.getRequestId().trim(), dto.getTaskType())));
    }

    @GetMapping
    public ResponseEntity<Result<List<CouponVO>>> listMine(
            @RequestParam(name = "tab", required = false) String tab) {
        return ResponseEntity.ok(Result.success(queryService.listMine(tab)));
    }
}
