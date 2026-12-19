package elm.trade.service.impl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import elm.api.client.ShopClient;
import elm.common.ItemType;
import elm.common.OrderStatus;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.vo.MerchantAnalyticsVO;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@ExtendWith(MockitoExtension.class)
@DisplayName("商家端经营数据看板统计")
class MerchantAnalyticsServiceTest {

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-19T06:00:00Z"), SHANGHAI);

    @Mock private OrderMapper orderMapper;
    @Mock private OrderDetailMapper orderDetailMapper;
    @Mock private ShopClient shopClient;

    private MerchantAnalyticsService service;

    @BeforeAll
    static void initTables() {
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Order.class);
        TableInfoHelper.initTableInfo(assistant, OrderDetail.class);
    }

    @BeforeEach
    void setUp() {
        service = new MerchantAnalyticsService(orderMapper, orderDetailMapper, shopClient, FIXED_CLOCK);
    }

    @Test
    @DisplayName("按店铺统计营业额、有效订单、客单价、完成率、连续每日趋势与热销菜品排行")
    void summarizesTurnoverOrdersDailyTrendsAndTopItems() {
        Order todayCompleted = order(1L, OrderStatus.COMPLETED, "48.00", LocalDateTime.of(2026, 12, 19, 11, 30));
        Order todayPending = order(2L, OrderStatus.PENDING_DISPATCH, "32.00", LocalDateTime.of(2026, 12, 19, 12, 15));
        Order yesterdayCompleted = order(3L, OrderStatus.COMPLETED, "20.00", LocalDateTime.of(2026, 12, 18, 18, 0));
        Order cancelled = order(4L, OrderStatus.CANCELLED, "99.00", LocalDateTime.of(2026, 12, 19, 10, 0));

        when(orderMapper.selectList(any()))
                .thenReturn(List.of(todayCompleted, todayPending, yesterdayCompleted, cancelled));
        when(orderDetailMapper.selectList(any()))
                .thenReturn(
                        List.of(
                                detail(1L, "招牌牛肉饭", ItemType.DISH, 2, "36.00"),
                                detail(1L, "酸梅汤", ItemType.DISH, 1, "12.00"),
                                detail(2L, "招牌牛肉饭", ItemType.DISH, 1, "18.00"),
                                detail(3L, "番茄鸡蛋面", ItemType.DISH, 1, "20.00")));

        MerchantAnalyticsVO vo = service.summarize(9L, 101L, 7);

        verify(shopClient).assertOwnedBy(101L, 9L);
        assertEquals(7, vo.getDays());
        assertEquals(0, new BigDecimal("100.00").compareTo(vo.getTotalTurnover()));
        assertEquals(0, new BigDecimal("80.00").compareTo(vo.getTodayTurnover()));
        assertEquals(4, vo.getTotalOrders());
        assertEquals(3, vo.getValidOrders());
        assertEquals(2, vo.getCompletedOrders());
        assertEquals(1, vo.getCancelledOrders());
        assertEquals(1, vo.getPendingOrders());
        assertEquals(2, vo.getTodayOrders());
        assertEquals(0, new BigDecimal("33.33").compareTo(vo.getAvgOrderAmount()));
        assertEquals(66.7, vo.getCompletionRate(), 0.1);
        assertEquals(7, vo.getDailyTrends().size());
        assertEquals("2026-12-13", vo.getDailyTrends().get(0).getDate());
        assertEquals("2026-12-19", vo.getDailyTrends().get(6).getDate());
        assertEquals(0, new BigDecimal("80.00").compareTo(vo.getDailyTrends().get(6).getTurnover()));
        assertEquals(2, vo.getDailyTrends().get(6).getValidOrders());
        assertEquals(1, vo.getDailyTrends().get(6).getCancelledOrders());
        assertEquals("招牌牛肉饭", vo.getTopItems().get(0).getItemName());
        assertEquals(3, vo.getTopItems().get(0).getQuantity());
        assertEquals(0, new BigDecimal("54.00").compareTo(vo.getTopItems().get(0).getSalesAmount()));
    }

    @Test
    @DisplayName("无订单时返回零值与连续空趋势，且不查明细表")
    void returnsZeroMetricsAndContinuousTrendsWhenNoOrders() {
        when(orderMapper.selectList(any())).thenReturn(List.of());

        MerchantAnalyticsVO vo = service.summarize(9L, 101L, 14);

        verify(shopClient).assertOwnedBy(101L, 9L);
        verify(orderDetailMapper, never()).selectList(any());
        assertEquals(14, vo.getDays());
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getTotalTurnover()));
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getAvgOrderAmount()));
        assertEquals(14, vo.getDailyTrends().size());
        assertTrue(vo.getTopItems().isEmpty());
    }

    private static Order order(Long id, int status, String payable, LocalDateTime createdAt) {
        Order o = new Order();
        o.setId(id);
        o.setShopId(101L);
        o.setStatus(status);
        o.setPayableAmount(new BigDecimal(payable));
        o.setAmount(new BigDecimal(payable));
        o.setCreatedAt(createdAt);
        return o;
    }

    private static OrderDetail detail(
            Long orderId, String name, int itemType, int qty, String amount) {
        OrderDetail d = new OrderDetail();
        d.setOrderId(orderId);
        d.setItemName(name);
        d.setItemType(itemType);
        d.setQuantity(qty);
        d.setAmount(new BigDecimal(amount));
        return d;
    }
}
