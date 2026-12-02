package elm.trade.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import elm.trade.entity.Order;
import elm.trade.mapper.OrderMapper;
import elm.trade.service.impl.OrderHistoryService;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** 交易模块对红包模块端口的实现 */
@ExtendWith(MockitoExtension.class)
@DisplayName("顾客活跃端口 OrderHistoryService")
class OrderHistoryServiceTest {

    @Mock private OrderMapper orderMapper;

    @InjectMocks private OrderHistoryService adapter;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), Order.class);
    }

    @Test
    @DisplayName("有订单返回 true，查询限定该用户")
    void hasOrders_trueWhenAny() {
        when(orderMapper.selectCount(any())).thenReturn(2);

        assertTrue(adapter.hasOrders(7L));

        ArgumentCaptor<LambdaQueryWrapper<Order>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(orderMapper).selectCount(captor.capture());
        assertTrue(captor.getValue().getTargetSql().contains("user_id"));
    }

    @Test
    @DisplayName("无订单返回 false")
    void hasOrders_falseWhenNone() {
        when(orderMapper.selectCount(any())).thenReturn(0);

        assertFalse(adapter.hasOrders(7L));
    }
}
