package elm.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.coupon.port.CustomerActivityPort;
import elm.entity.Order;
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
        return orderMapper.selectCount(new LambdaQueryWrapper<Order>().eq(Order::getUserId, userId)) > 0;
    }
}
