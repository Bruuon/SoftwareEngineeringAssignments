package elm.service.impl;

import elm.coupon.port.CustomerActivityPort;
import elm.mapper.OrderMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** 交易模块回答红包模块的问题："这个顾客下过单吗" */
@Component
public class OrderHistoryAdapter implements CustomerActivityPort {

    @Autowired
    private OrderMapper orderMapper;

    @Override
    public boolean hasOrders(Long userId) {
        throw new UnsupportedOperationException("待实现");
    }
}
