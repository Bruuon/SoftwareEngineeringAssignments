package elm.coupon.service.impl;

import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.CouponInflateService;
import elm.coupon.support.RandomSource;
import elm.coupon.vo.InflateResultVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;

/** 红灯阶段，方法体待实现 */
@Service
public class CouponInflateServiceImpl implements CouponInflateService {

    @Autowired
    private CouponMapper couponMapper;

    @Autowired
    private CouponTemplateMapper templateMapper;

    @Autowired
    private CouponLogMapper logMapper;

    private Clock clock = Clock.systemDefaultZone();

    private RandomSource random = RandomSource.DEFAULT;

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    public void setRandom(RandomSource random) {
        this.random = random;
    }

    @Override
    public InflateResultVO inflate(String couponCode, String requestId) {
        throw new UnsupportedOperationException("待实现");
    }
}
