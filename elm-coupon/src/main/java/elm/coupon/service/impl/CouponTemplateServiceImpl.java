package elm.coupon.service.impl;

import elm.coupon.dto.CreateTemplateDTO;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.CouponTemplateService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** 红灯阶段，方法体待实现 */
@Service
public class CouponTemplateServiceImpl implements CouponTemplateService {

    @Autowired
    private CouponTemplateMapper templateMapper;

    @Override
    public CouponTemplate create(CreateTemplateDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public CouponTemplate getById(Long id) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void activate(Long id) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void pause(Long id) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void end(Long id) {
        throw new UnsupportedOperationException("待实现");
    }
}
