package elm.coupon.service.impl;

import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.CouponQueryService;
import elm.coupon.vo.CouponVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;

/** 红灯阶段，方法体待实现 */
@Service
public class CouponQueryServiceImpl implements CouponQueryService {

    @Autowired
    private CouponMapper couponMapper;

    @Autowired
    private CouponTemplateMapper templateMapper;

    private Clock clock = Clock.systemDefaultZone();

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    @Override
    public List<CouponVO> listMine(String tab) {
        throw new UnsupportedOperationException("待实现");
    }
}
