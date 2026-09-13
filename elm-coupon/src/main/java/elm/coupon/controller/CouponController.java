package elm.coupon.controller;

import elm.common.Result;
import elm.coupon.dto.ClaimDTO;
import elm.coupon.service.CouponGrantService;
import elm.coupon.service.CouponQueryService;
import elm.coupon.service.CouponTemplateService;
import elm.coupon.vo.CouponVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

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
        throw new UnsupportedOperationException("待实现");
    }

    @GetMapping
    public ResponseEntity<Result<List<CouponVO>>> listMine(@RequestParam(required = false) String tab) {
        throw new UnsupportedOperationException("待实现");
    }
}
