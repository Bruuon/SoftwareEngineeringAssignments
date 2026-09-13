package elm.coupon.controller;

import elm.common.Result;
import elm.coupon.dto.CreateTemplateDTO;
import elm.coupon.dto.TemplateStatusDTO;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.service.CouponTemplateService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 红包模板（运营后台）。
 *
 *   POST /api/v1/coupon-templates              新建（草稿）
 *   GET  /api/v1/coupon-templates/{id}         详情
 *   PUT  /api/v1/coupon-templates/{id}/status  上线 / 暂停 / 结束
 *
 * 状态变更用 PUT 到子资源而不是动词 URI：它是幂等的状态赋值。
 * 只有平台管理员可以操作，顾客与商家一律 403。
 */
@RestController
@RequestMapping("/api/v1/coupon-templates")
public class CouponTemplateController {

    @Autowired
    private CouponTemplateService templateService;

    @PostMapping
    public ResponseEntity<Result<CouponTemplate>> create(@RequestBody CreateTemplateDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @GetMapping("/{id}")
    public ResponseEntity<Result<CouponTemplate>> get(@PathVariable Long id) {
        throw new UnsupportedOperationException("待实现");
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<Result<Object>> changeStatus(@PathVariable Long id, @RequestBody TemplateStatusDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }
}
