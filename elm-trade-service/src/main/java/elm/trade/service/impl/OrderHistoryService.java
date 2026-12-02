package elm.trade.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.trade.entity.Order;
import elm.trade.mapper.OrderMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

/** 交易模块回答红包模块的问题："这个顾客下过单吗" */
@Component
@RequiredArgsConstructor
public class OrderHistoryService {

    private final OrderMapper orderMapper;

    public boolean hasOrders(Long userId) {
        return orderMapper.selectCount(new LambdaQueryWrapper<Order>().eq(Order::getUserId, userId))
                > 0;
    }
}
