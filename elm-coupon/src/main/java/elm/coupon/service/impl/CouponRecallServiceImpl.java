package elm.coupon.service.impl;

import elm.coupon.mapper.CouponMapper;
import elm.coupon.port.CustomerActivityPort;
import elm.coupon.service.CouponGrantService;
import elm.coupon.service.CouponRecallService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;

/** 红灯阶段，方法体待实现 */
@Service
public class CouponRecallServiceImpl implements CouponRecallService {

    @Autowired
    private CouponMapper couponMapper;

    @Autowired
    private CouponGrantService grantService;

    @Autowired
    private CustomerActivityPort customerActivity;

    /** 回归红包模板 id，为空则不召回 */
    @Value("${elm.coupon.recall.template-id:#{null}}")
    private Long recallTemplateId;

    /** 新人红包全部过期后再等几天才召回 */
    @Value("${elm.coupon.recall.days-after-expiry:7}")
    private int daysAfterExpiry = 7;

    private Clock clock = Clock.systemDefaultZone();

    public void setRecallTemplateId(Long recallTemplateId) {
        this.recallTemplateId = recallTemplateId;
    }

    public void setDaysAfterExpiry(int daysAfterExpiry) {
        this.daysAfterExpiry = daysAfterExpiry;
    }

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    @Override
    public int recallExpiredNewcomers() {
        throw new UnsupportedOperationException("待实现");
    }
}
