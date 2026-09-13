package elm.coupon.service.impl;

import elm.coupon.entity.Coupon;
import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.CouponGrantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;

/** 红灯阶段，方法体待实现 */
@Service
public class CouponGrantServiceImpl implements CouponGrantService {

    @Autowired
    private CouponTemplateMapper templateMapper;

    @Autowired
    private CouponMapper couponMapper;

    @Autowired
    private CouponLogMapper logMapper;

    /** 有效期计算依赖"现在"，可替换的时钟让测试能钉死时间 */
    private Clock clock = Clock.systemDefaultZone();

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Coupon claim(Long templateId, String requestId) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public Coupon grantTo(Long userId, Long templateId, String requestId, String source) {
        throw new UnsupportedOperationException("待实现");
    }
}
