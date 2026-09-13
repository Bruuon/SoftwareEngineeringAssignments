package elm.coupon.service.impl;

import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.model.CouponOption;
import elm.coupon.model.OrderSnapshot;
import elm.coupon.rule.CouponRuleRegistry;
import elm.coupon.service.CouponUsageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

/** 红灯阶段，方法体待实现 */
@Service
public class CouponUsageServiceImpl implements CouponUsageService {

    @Autowired
    private CouponMapper couponMapper;

    @Autowired
    private CouponTemplateMapper templateMapper;

    @Autowired
    private CouponLogMapper logMapper;

    @Autowired
    private CouponRuleRegistry ruleRegistry;

    private Clock clock = Clock.systemDefaultZone();

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    @Override
    public List<CouponOption> listOptions(OrderSnapshot order) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public Optional<CouponOption> recommend(OrderSnapshot order) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public CouponOption evaluate(String couponCode, OrderSnapshot order) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public long use(String couponCode, OrderSnapshot order, Long orderId) {
        throw new UnsupportedOperationException("待实现");
    }
}
