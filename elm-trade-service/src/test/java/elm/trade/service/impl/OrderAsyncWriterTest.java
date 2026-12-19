package elm.trade.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import elm.api.client.ShopClient;
import elm.common.ItemType;
import elm.common.OrderStatus;
import elm.common.event.OrderCreatedEvent;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.service.OrderPendingStore;
import elm.trade.service.StockReservation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;

/** 消费端落库行为：幂等、扣数据库库存、取消与失败补偿。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("订单创建事件消费")
class OrderAsyncWriterTest {

    @Mock private OrderMapper orders;
    @Mock private OrderDetailMapper details;
    @Mock private ShopClient shopClient;
    @Mock private StockReservation stockReservation;
    @Mock private OrderPendingStore pendingStore;
    @Mock private OrderCompensation compensation;
    @Mock private OrderQueryCache orderCache;
    @Mock private MerchantOrderListCache merchantOrderListCache;

    private OrderAsyncWriter writer;

    @BeforeEach
    void setUp() {
        writer =
                new OrderAsyncWriter(
                        orders, details, shopClient, stockReservation, pendingStore, compensation,
                        orderCache, merchantOrderListCache);
        when(orders.selectCount(any())).thenReturn(0);
        when(orders.insert(any(Order.class))).thenReturn(1);
    }

    @Test
    @DisplayName("消费事件后订单与明细落库，并确认预扣、清理快照")
    void persist_writesOrderDetailsAndConfirmsReservation() {
        OrderCreatedEvent event = event();

        writer.persist(event);

        ArgumentCaptor<Order> order = ArgumentCaptor.forClass(Order.class);
        verify(orders).insert(order.capture());
        assertEquals("ORD-1", order.getValue().getOrderNo());
        assertEquals(60L, order.getValue().getId());
        verify(details).insert(any(OrderDetail.class));
        verify(shopClient).deductStock(21L, 2);
        verify(stockReservation).confirm("r1");
        verify(pendingStore).remove(60L);
        verify(orderCache).invalidateAfterCommit(1L, 60L);
        verify(merchantOrderListCache).invalidateAfterCommit(11L);
    }

    @Test
    @DisplayName("重复消息按订单号幂等，不再重复插入")
    void persist_isIdempotentByOrderNo() {
        when(orders.selectCount(any())).thenReturn(1);
        OrderCreatedEvent event = event();

        writer.persist(event);

        verify(orders, never()).insert(any(Order.class));
        verify(details, never()).insert(any(OrderDetail.class));
        verify(stockReservation).confirm("r1");
        verify(pendingStore).remove(60L);
    }

    @Test
    @DisplayName("下单后已取消：不落库，回补库存并退回资金优惠")
    void persist_cancelledBeforePersist_compensates() {
        when(pendingStore.isCancelled("ORD-1")).thenReturn(true);
        OrderCreatedEvent event = event();

        writer.persist(event);

        verify(orders, never()).insert(any(Order.class));
        verify(stockReservation).release("r1");
        verify(compensation).releaseBenefits(any(Order.class));
        verify(pendingStore).remove(60L);
    }

    @Test
    @DisplayName("数据库库存扣减失败：订单标记取消、回补 Redis 库存并退款")
    void persist_databaseStockFailure_cancelsOrder() {
        doThrow(new RuntimeException("库存不足")).when(shopClient).deductStock(anyLong(), anyInt());
        OrderCreatedEvent event = event();

        writer.persist(event);

        ArgumentCaptor<Order> update = ArgumentCaptor.forClass(Order.class);
        verify(orders).update(update.capture(), any());
        assertEquals(OrderStatus.CANCELLED, update.getValue().getStatus());
        verify(stockReservation).restore(any());
        verify(compensation).releaseBenefits(any(Order.class));
        verify(pendingStore).remove(60L);
    }

    @Test
    @DisplayName("明细全部为套餐时不扣数据库菜品库存")
    void persist_setmealOnlySkipsStockDeduction() {
        OrderCreatedEvent event = event();
        event.getLines().get(0).setItemType(ItemType.SETMEAL);
        event.getLines().get(0).setDishId(null);
        event.getLines().get(0).setSetmealId(200L);

        writer.persist(event);

        verify(shopClient, never()).deductStock(anyLong(), anyInt());
        verify(details).insert(any(OrderDetail.class));
    }

    static OrderCreatedEvent event() {
        OrderCreatedEvent event = new OrderCreatedEvent();
        event.setOrderId(60L);
        event.setOrderNo("ORD-1");
        event.setUserId(1L);
        event.setShopId(11L);
        event.setAddressBookId(31L);
        event.setStatus(OrderStatus.PENDING_DISPATCH);
        event.setPaymentMethod(2);
        event.setAmount(new BigDecimal("19.80"));
        event.setDiscountAmount(BigDecimal.ZERO);
        event.setDeliveryFee(BigDecimal.ZERO);
        event.setPointCount(0);
        event.setPointDiscountAmount(BigDecimal.ZERO);
        event.setPayableAmount(new BigDecimal("19.80"));
        event.setConsignee("张三");
        event.setPhone("13800000001");
        event.setRegion("浙江");
        event.setAddressDetail("文一西路 100 号");
        event.setCreatedAt("2026-12-16T12:00:00");
        event.setPaidAt("2026-12-16T12:00:00");
        event.setReservationId("r1");
        OrderCreatedEvent.Line line = new OrderCreatedEvent.Line();
        line.setItemType(ItemType.DISH);
        line.setDishId(21L);
        line.setItemName("宫保鸡丁");
        line.setUnitPrice(new BigDecimal("9.90"));
        line.setQuantity(2);
        line.setAmount(new BigDecimal("19.80"));
        event.setLines(List.of(line));
        return event;
    }
}
