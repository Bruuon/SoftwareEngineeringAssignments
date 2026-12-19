package elm.trade.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.api.client.AccountClient;
import elm.api.client.CouponClient;
import elm.api.client.PointClient;
import elm.api.client.ShopClient;
import elm.api.dto.AddressSnapshotDTO;
import elm.api.dto.CouponEvaluationDTO;
import elm.api.dto.ItemPriceSnapshotDTO;
import elm.api.dto.OrderSnapshotDTO;
import elm.api.dto.ShopTradeSnapshotDTO;
import elm.common.ItemType;
import elm.common.LoginUser;
import elm.common.OrderStatus;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.event.OrderCreatedEvent;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.trade.domain.PreparedOrder;
import elm.trade.dto.CreateOrderDTO;
import elm.trade.dto.OrderQuery;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;
import elm.trade.entity.ShoppingCartItem;
import elm.trade.mapper.OrderCompletedOutboxMapper;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.mapper.OrderRefundMapper;
import elm.trade.mq.OrderCreatedPublisher;
import elm.trade.service.OrderPendingStore;
import elm.trade.service.StockReservation;
import elm.trade.service.impl.OrderCheckoutService;
import elm.trade.service.impl.OrderCompensation;
import elm.trade.service.impl.OrderReader;
import elm.trade.service.impl.OrderServiceImpl;
import elm.trade.vo.OrderDetailVO;
import elm.trade.vo.OrderVO;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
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
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 订单服务单元测试。所有外部依赖均被 mock，不加载 Spring 容器。
 *
 * <p>两条主线： 一是金额必须全程 BigDecimal——reggie 原版用 AtomicInteger 累加并 intValue()， 单价 9.90 买 3 份会记成 29
 * 元，是用户直接感知的资损； 二是跨店结算——购物车允许跨店，下单只能结算并清空指定店铺的行， 沿用原版那句无条件的 remove 会把用户在别家店挑好的商品一起清掉。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("订单服务 OrderService")
class OrderServiceImplTest {

    private static final long CURRENT_USER = 1L;
    private static final long OTHER_USER = 999L;
    private static final long SHOP_A = 7L;
    private static final long SHOP_B = 8L;
    private static final long ADDRESS_ID = 30L;
    private static final long DISH_ID = 100L;
    private static final long DISH_ID_2 = 101L;
    private static final long SETMEAL_ID = 200L;

    @Mock private OrderMapper orderMapper;

    @Mock private OrderDetailMapper orderDetailMapper;

    @Mock private OrderRefundMapper refundMapper;

    @Mock private CartService cartService;

    @Mock private ShopClient shopClient;

    @Mock private AccountClient accountClient;

    @Mock private CouponClient couponClient;

    @Mock private elm.api.client.WalletClient walletClient;

    @Mock private PointClient pointClient;

    @Mock private StockReservation stockReservation;

    @Mock private OrderCreatedPublisher orderCreatedPublisher;

    @Mock private OrderPendingStore pendingStore;

    private final List<OrderCreatedEvent> publishedEvents = new java.util.ArrayList<>();

    private OrderServiceImpl orderService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Order.class);
        TableInfoHelper.initTableInfo(assistant, OrderDetail.class);
    }

    private final java.util.concurrent.atomic.AtomicLong generatedOrderId =
            new java.util.concurrent.atomic.AtomicLong(600L);

    @BeforeEach
    void login() {
        orderService = serviceWithCoupons(true);
        UserContext.setCurrentUser(new LoginUser(CURRENT_USER, UserRole.CUSTOMER));
        // 下单同步阶段只投递事件，订单落库由消费者完成；这里收集事件供断言。
        org.mockito.Mockito.doAnswer(
                        invocation -> {
                            publishedEvents.add(invocation.getArgument(0));
                            return null;
                        })
                .when(orderCreatedPublisher)
                .publish(any(OrderCreatedEvent.class));
        when(stockReservation.reserve(any(), any(), any())).thenReturn("reservation-1");
        when(shopClient.shop(SHOP_A)).thenReturn(openShop(SHOP_A));
        when(accountClient.address(ADDRESS_ID)).thenReturn(address());
        when(shopClient.item(ItemType.DISH, DISH_ID)).thenReturn(dish(DISH_ID, "宫保鸡丁", "9.90"));
        when(shopClient.item(ItemType.DISH, DISH_ID_2))
                .thenReturn(dish(DISH_ID_2, "鱼香肉丝", "15.50"));
        when(shopClient.item(ItemType.SETMEAL, SETMEAL_ID)).thenReturn(setmeal());
    }

    private OrderServiceImpl serviceWithCoupons(boolean enabled) {
        OrderReader reader = new OrderReader(orderMapper, orderDetailMapper, shopClient, refundMapper);
        OrderCompensation compensation =
                new OrderCompensation(stockReservation, walletClient, couponClient, pointClient);
        OrderCheckoutService checkout =
                new OrderCheckoutService(
                        orderMapper,
                        orderDetailMapper,
                        cartService,
                        shopClient,
                        accountClient,
                        couponClient,
                        enabled, walletClient, Clock.systemUTC(), pointClient,
                        stockReservation, compensation);
        return new OrderServiceImpl(
                orderMapper,
                orderDetailMapper,
                shopClient,
                checkout,
                couponClient,
                reader,
                Clock.systemUTC(), walletClient, refundMapper,
                org.mockito.Mockito.mock(OrderCompletedOutboxMapper.class), pointClient,
                new elm.trade.service.impl.OrderQueryCache(null, null,
                        new elm.trade.service.impl.OrderCacheMetrics(
                                new io.micrometer.core.instrument.simple.SimpleMeterRegistry()),
                        false, false),
                new elm.trade.service.impl.MerchantOrderListCache(null, null,
                        new elm.trade.service.impl.OrderCacheMetrics(
                                new io.micrometer.core.instrument.simple.SimpleMeterRegistry()),
                        false),
                orderCreatedPublisher, pendingStore, cartService, stockReservation);
    }

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    // ---------------- 下单主流程 ----------------

    @Test
    @DisplayName("下单只投递创建事件，订单与明细不在同步链路落库")
    void create_publishesEventWithoutSynchronousInsert() {
        givenCart(dishRow(1L, DISH_ID, 1), dishRow(2L, DISH_ID_2, 1));

        orderService.create(orderDTO(SHOP_A));

        verify(orderCreatedPublisher, times(1)).publish(any(OrderCreatedEvent.class));
        verify(orderMapper, never()).insert(any());
        verify(orderDetailMapper, never()).insert(any());
        assertEquals(2, publishedEvents.get(0).getLines().size());
    }

    @Test
    @DisplayName("明细条数与购物车项数一致，且全部挂在同一订单下")
    void create_detailCountMatchesCartRows() {
        givenCart(dishRow(1L, DISH_ID, 1), dishRow(2L, DISH_ID_2, 2), setmealRow(3L, 1));

        orderService.create(orderDTO(SHOP_A));

        List<OrderDetail> details = capturedDetails();
        assertEquals(3, details.size());
        Long orderId = details.get(0).getOrderId();
        assertNotNull(orderId, "明细必须带上订单 id");
        assertTrue(
                details.stream().allMatch(d -> orderId.equals(d.getOrderId())),
                "同一次下单的明细必须挂在同一个订单下");
    }

    @Test
    @DisplayName("下单后只清空该店铺的购物车")
    void create_clearsOnlyThatShopCart() {
        givenCart(dishRow(1L, DISH_ID, 1));

        orderService.create(orderDTO(SHOP_A));

        verify(cartService, times(1)).clear(SHOP_A);
        verify(cartService, never()).clear(null);
    }

    @Test
    @DisplayName("事件投递失败时回滚预扣库存与资金优惠，购物车不清空")
    void create_whenPublishFailsRollsBack() {
        givenCart(dishRow(1L, DISH_ID, 1));
        doThrow(new BusinessException("消息队列不可用"))
                .when(orderCreatedPublisher)
                .publish(any(OrderCreatedEvent.class));

        assertThrows(BusinessException.class, () -> orderService.create(orderDTO(SHOP_A)));

        verify(stockReservation).release("reservation-1");
        verify(cartService, never()).clear(any());
        verify(pendingStore).remove(any());
    }

    @Test
    @DisplayName("下单成功后保存订单快照，供落库前的详情查询兜底")
    void create_savesPendingSnapshot() {
        givenCart(dishRow(1L, DISH_ID, 1));

        OrderVO vo = orderService.create(orderDTO(SHOP_A));

        verify(pendingStore).save(any(OrderCreatedEvent.class), anyString());
        assertNotNull(vo.getId(), "订单 id 在同步阶段生成，前端可以直接跳详情");
        assertTrue(
                vo.getId() > 0 && vo.getId() <= 9_007_199_254_740_991L,
                "订单 id 必须落在 JavaScript 安全整数范围内（<= 2^53 - 1），避免前端与压测解析丢精度: " + vo.getId());
    }

    @Test
    @DisplayName("只结算指定店铺的购物车行")
    void create_settlesOnlyThatShop() {
        givenCart(dishRow(1L, DISH_ID, 1));

        orderService.create(orderDTO(SHOP_A));

        verify(cartService).lockForCheckout(SHOP_A);
    }

    @Test
    @DisplayName("订单初始状态为待派送")
    void create_setsStatusPendingDispatch() {
        givenCart(dishRow(1L, DISH_ID, 1));

        orderService.create(orderDTO(SHOP_A));

        assertEquals(
                OrderStatus.PENDING_DISPATCH, capturedOrder().getStatus(), "阶段一不接支付，下单直接进入待派送");
    }

    @Test
    @DisplayName("订单归属指定店铺与当前用户")
    void create_setsShopIdAndUserId() {
        givenCart(dishRow(1L, DISH_ID, 1));

        orderService.create(orderDTO(SHOP_A));

        Order order = capturedOrder();
        assertEquals(SHOP_A, order.getShopId());
        assertEquals(CURRENT_USER, order.getUserId(), "用户身份取自登录态");
    }

    @Test
    @DisplayName("收货地址以快照形式落库，事后改地址簿不影响历史订单")
    void create_snapshotsAddress() {
        givenCart(dishRow(1L, DISH_ID, 1));

        orderService.create(orderDTO(SHOP_A));

        Order order = capturedOrder();
        assertEquals("张三", order.getConsignee());
        assertEquals("13800138000", order.getPhone());
        assertEquals("浙江省杭州市西湖区", order.getRegion());
        assertEquals("文一西路 100 号", order.getAddressDetail());
    }

    @Test
    @DisplayName("连续下单的订单号不重复")
    void create_generatesUniqueOrderNo() {
        givenCart(dishRow(1L, DISH_ID, 1));

        orderService.create(orderDTO(SHOP_A));
        orderService.create(orderDTO(SHOP_A));

        assertEquals(2, publishedEvents.size());
        assertNotEquals(
                publishedEvents.get(0).getOrderNo(),
                publishedEvents.get(1).getOrderNo());
    }

    // ---------------- 金额 ----------------

    @Test
    @DisplayName("金额保留两位小数，不得截断")
    void create_keepsTwoDecimals() {
        givenCart(dishRow(1L, DISH_ID, 3));

        orderService.create(orderDTO(SHOP_A));

        assertEquals(
                0,
                new BigDecimal("29.70").compareTo(capturedOrder().getAmount()),
                "9.90 × 3 应为 29.70，转 int 会变成 29 元，是资损");
    }

    @Test
    @DisplayName("订单金额等于各明细金额之和")
    void create_sumsAllDetails() {
        givenCart(dishRow(1L, DISH_ID, 2), dishRow(2L, DISH_ID_2, 1));

        orderService.create(orderDTO(SHOP_A));

        assertEquals(
                0,
                new BigDecimal("35.30").compareTo(capturedOrder().getAmount()),
                "9.90×2 + 15.50×1 = 35.30");
    }

    @Test
    @DisplayName("明细保存商品名称与单价快照，商家事后改价不影响历史订单")
    void create_snapshotsItemNameAndPrice() {
        givenCart(dishRow(1L, DISH_ID, 3));

        orderService.create(orderDTO(SHOP_A));

        OrderDetail detail = capturedDetails().get(0);
        assertEquals("宫保鸡丁", detail.getItemName());
        assertEquals(0, new BigDecimal("9.90").compareTo(detail.getUnitPrice()));
        assertEquals(3, detail.getQuantity());
        assertEquals(0, new BigDecimal("29.70").compareTo(detail.getAmount()));
    }

    // ---------------- 参数校验 ----------------

    @Test
    @DisplayName("未指定店铺时拒绝下单")
    void create_rejectsNullShopId() {
        assertThrows(ParamException.class, () -> orderService.create(orderDTO(null)));
        verify(orderCreatedPublisher, never()).publish(any());
    }

    @Test
    @DisplayName("未指定收货地址时拒绝下单")
    void create_rejectsNullAddressId() {
        CreateOrderDTO dto = orderDTO(SHOP_A);
        dto.setAddressId(null);

        assertThrows(ParamException.class, () -> orderService.create(dto));
        verify(orderCreatedPublisher, never()).publish(any());
    }

    // ---------------- 业务规则 ----------------

    @Test
    @DisplayName("该店铺购物车为空时不能下单")
    void create_rejectsEmptyCart() {
        givenCart();

        assertThrows(BusinessException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderCreatedPublisher, never()).publish(any());
    }

    @Test
    @DisplayName("购物车查询返回 null 时抛业务异常而不是空指针")
    void create_rejectsNullCart() {
        when(cartService.lockForCheckout(anyLong())).thenReturn(null);

        assertThrows(BusinessException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderCreatedPublisher, never()).publish(any());
    }

    @Test
    @DisplayName("店铺临时闭店时不能下单")
    void create_rejectsClosedShop() {
        // 能否下单由 ShopService 统一判定，订单不自己重写一遍规则
        ShopTradeSnapshotDTO closed = new ShopTradeSnapshotDTO();
        closed.setUnavailableReason("该店铺临时闭店中，不可下单");
        when(shopClient.shop(SHOP_A)).thenReturn(closed);
        givenCart(dishRow(1L, DISH_ID, 1));

        assertThrows(BusinessException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderCreatedPublisher, never()).publish(any());
    }

    @Test
    @DisplayName("下单前调用店铺可用性校验，不自行判定店铺状态")
    void create_delegatesShopCheck() {
        givenCart(dishRow(1L, DISH_ID, 1));

        orderService.create(orderDTO(SHOP_A));

        verify(shopClient).shop(SHOP_A);
    }

    @Test
    @DisplayName("下单时按明细一次性预扣 Redis 库存")
    void create_reservesStockBeforePublishing() {
        givenCart(dishRow(1L, DISH_ID, 3), dishRow(2L, DISH_ID_2, 2));

        orderService.create(orderDTO(SHOP_A));

        verify(stockReservation, times(1)).reserve(any(), any(), any());
        assertEquals(2, publishedEvents.get(0).getLines().size());
    }

    @Test
    @DisplayName("套餐不占库存：预扣请求只包含菜品行")
    void create_skipsStockForSetmeal() {
        givenCart(setmealRow(1L, 2));

        orderService.create(orderDTO(SHOP_A));

        verify(stockReservation, times(1)).reserve(any(), any(), any());
        verify(orderCreatedPublisher).publish(any(OrderCreatedEvent.class));
    }

    @Test
    @DisplayName("库存不足时异常向外传播，不投递订单创建事件")
    void create_propagatesOutOfStock() {
        givenCart(dishRow(1L, DISH_ID, 3));
        when(stockReservation.reserve(any(), any(), any()))
                .thenThrow(new BusinessException("库存不足"));

        assertThrows(BusinessException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderCreatedPublisher, never()).publish(any());
        verify(orderDetailMapper, never()).insert(any());
    }

    // ---------------- 权限与存在性 ----------------

    @Test
    @DisplayName("收货地址不存在时不能下单")
    void create_propagatesMissingAddress() {
        givenCart(dishRow(1L, DISH_ID, 1));
        when(accountClient.address(ADDRESS_ID)).thenThrow(new NotFoundException("地址不存在"));

        assertThrows(NotFoundException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderCreatedPublisher, never()).publish(any());
    }

    @Test
    @DisplayName("不能使用他人的收货地址下单")
    void create_propagatesForbiddenAddress() {
        givenCart(dishRow(1L, DISH_ID, 1));
        when(accountClient.address(ADDRESS_ID)).thenThrow(new ForbiddenException("无权使用他人的收货地址"));

        assertThrows(ForbiddenException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderCreatedPublisher, never()).publish(any());
    }

    // ---------------- 起送价与配送费 ----------------

    @Test
    @DisplayName("商品总额低于起送价时拒绝下单，原因说明还差多少")
    void create_rejectsBelowMinOrder() {
        givenShopFees(SHOP_A, "30.00", "3.00");
        givenCart(dishRow(1L, DISH_ID, 2)); // 19.80 < 30

        BusinessException ex =
                assertThrows(BusinessException.class, () -> orderService.create(orderDTO(SHOP_A)));

        assertTrue(ex.getMessage().contains("起送"), ex.getMessage());
        assertTrue(ex.getMessage().contains("10.20"), "还差 10.20 元：" + ex.getMessage());
        verify(orderCreatedPublisher, never()).publish(any());
        verify(stockReservation, never()).reserve(any(), any(), any());
    }

    @Test
    @DisplayName("恰好达到起送价即可下单")
    void create_allowsAtMinOrder() {
        givenShopFees(SHOP_A, "29.70", "3.00");
        givenCart(dishRow(1L, DISH_ID, 3)); // 29.70

        orderService.create(orderDTO(SHOP_A));

        verify(orderCreatedPublisher).publish(any(OrderCreatedEvent.class));
    }

    @Test
    @DisplayName("配送费从店铺配置定格进订单并计入应付")
    void create_addsDeliveryFeeToPayable() {
        givenShopFees(SHOP_A, "0", "3.00");
        givenCart(dishRow(1L, DISH_ID, 3)); // 29.70

        orderService.create(orderDTO(SHOP_A));

        Order order = capturedOrder();
        assertEquals(0, new BigDecimal("3.00").compareTo(order.getDeliveryFee()));
        assertEquals(
                0, new BigDecimal("32.70").compareTo(order.getPayableAmount()), "29.70 + 3.00");
    }

    @Test
    @DisplayName("红包只抵商品，不抵配送费；快照里的商品总额不含配送费")
    void create_couponNeverDiscountsDeliveryFee() {
        givenShopFees(SHOP_A, "0", "3.00");
        givenCart(dishRow(1L, DISH_ID, 3)); // 29.70
        givenCouponEvaluates("CODE1", 1200);

        orderService.create(orderDTOWithCoupon("CODE1"));

        Order order = capturedOrder();
        assertEquals(
                0, new BigDecimal("20.70").compareTo(order.getPayableAmount()), "29.70 - 12 + 3");
        ArgumentCaptor<OrderSnapshotDTO> captor = ArgumentCaptor.forClass(OrderSnapshotDTO.class);
        verify(couponClient).evaluate(eq("CODE1"), captor.capture());
        assertEquals(2970, captor.getValue().getItemsTotal(), "基数是商品总额");
        assertEquals(300, captor.getValue().getDeliveryFee(), "配送费单独带给红包模块，留给免配送费券");
    }

    @Test
    @DisplayName("店铺没配配送费时按 0 处理，应付等于商品总额")
    void create_defaultsDeliveryFeeToZero() {
        ShopTradeSnapshotDTO shop = openShop(SHOP_A);
        shop.setDeliveryFee(null);
        shop.setMinOrderAmount(null);
        when(shopClient.shop(SHOP_A)).thenReturn(shop);
        givenCart(dishRow(1L, DISH_ID, 3));

        orderService.create(orderDTO(SHOP_A));

        Order order = capturedOrder();
        assertEquals(0, BigDecimal.ZERO.compareTo(order.getDeliveryFee()));
        assertEquals(0, new BigDecimal("29.70").compareTo(order.getPayableAmount()));
    }

    @Test
    @DisplayName("CR-2 免配送费券：应付减去配送费，商品金额不动")
    void create_freeDeliveryCouponWaivesFee() {
        givenShopFees(SHOP_A, "0", "3.00");
        givenCart(dishRow(1L, DISH_ID, 3)); // 29.70
        givenCouponEvaluates("FREE1", 300);

        orderService.create(orderDTOWithCoupon("FREE1"));

        Order order = capturedOrder();
        assertEquals(0, new BigDecimal("29.70").compareTo(order.getAmount()));
        assertEquals(0, new BigDecimal("3.00").compareTo(order.getDiscountAmount()));
        assertEquals(0, new BigDecimal("3.00").compareTo(order.getDeliveryFee()), "配送费本身照记");
        assertEquals(
                0, new BigDecimal("29.70").compareTo(order.getPayableAmount()), "29.70 − 3 + 3");
    }

    // ---------------- 红包 ----------------

    @Test
    @DisplayName("带券下单：优惠额与应付金额落库，商品总额不变")
    void create_appliesCouponDiscount() {
        givenCart(dishRow(1L, DISH_ID, 3)); // 9.90 × 3 = 29.70
        givenCouponEvaluates("CODE1", 1200);

        orderService.create(orderDTOWithCoupon("CODE1"));

        Order order = capturedOrder();
        assertEquals(0, new BigDecimal("29.70").compareTo(order.getAmount()), "商品总额不受券影响");
        assertEquals(0, new BigDecimal("12.00").compareTo(order.getDiscountAmount()));
        assertEquals(0, new BigDecimal("17.70").compareTo(order.getPayableAmount()));
        assertEquals("CODE1", order.getCouponCode());
    }

    @Test
    @DisplayName("核销红包后立即投递订单创建事件，订单 id 在同步阶段生成")
    void create_usesCouponBeforePublishingEvent() {
        givenCart(dishRow(1L, DISH_ID, 1));
        givenCouponEvaluates("CODE1", 500);

        OrderVO vo = orderService.create(orderDTOWithCoupon("CODE1"));

        org.mockito.InOrder inOrder =
                org.mockito.Mockito.inOrder(couponClient, orderCreatedPublisher);
        inOrder.verify(couponClient).use(eq("CODE1"), any(OrderSnapshotDTO.class), eq(vo.getId()));
        inOrder.verify(orderCreatedPublisher).publish(any(OrderCreatedEvent.class));
    }

    @Test
    @DisplayName("券不可用时拒绝下单，不落库不扣库存")
    void create_rejectsUnusableCoupon() {
        givenCart(dishRow(1L, DISH_ID, 1));
        when(couponClient.evaluate(eq("CODE1"), any(OrderSnapshotDTO.class)))
                .thenThrow(new BusinessException("还差 20.10 元可用"));

        BusinessException ex =
                assertThrows(
                        BusinessException.class,
                        () -> orderService.create(orderDTOWithCoupon("CODE1")));

        assertTrue(ex.getMessage().contains("还差"));
        verify(orderCreatedPublisher, never()).publish(any());
        verify(stockReservation, never()).reserve(any(), any(), any());
    }

    @Test
    @DisplayName("不带券下单：优惠为 0，应付等于商品总额，不触碰红包模块")
    void create_withoutCoupon_zeroDiscount() {
        givenCart(dishRow(1L, DISH_ID, 3));

        orderService.create(orderDTO(SHOP_A));

        Order order = capturedOrder();
        assertEquals(0, BigDecimal.ZERO.compareTo(order.getDiscountAmount()));
        assertEquals(0, new BigDecimal("29.70").compareTo(order.getPayableAmount()));
        verify(couponClient, never()).evaluate(any(), any());
        verify(couponClient, never()).use(any(), any(), any());
    }

    @Test
    @DisplayName("红包模块关闭时忽略券码，下单流程照常（降级）")
    void create_skipsCouponWhenDisabled() {
        orderService = serviceWithCoupons(false);
        givenCart(dishRow(1L, DISH_ID, 1));

        orderService.create(orderDTOWithCoupon("CODE1"));

        verify(couponClient, never()).evaluate(any(), any());
        verify(couponClient, never()).use(any(), any(), any());
        assertEquals(0, BigDecimal.ZERO.compareTo(capturedOrder().getDiscountAmount()));
    }

    @Test
    @DisplayName("传给红包模块的快照：店铺、商品总额、每行分类与金额")
    void create_buildsSnapshotWithCategories() {
        ItemPriceSnapshotDTO dish = dish(DISH_ID, "宫保鸡丁", "9.90");
        dish.setCategoryId(3L);
        when(shopClient.item(ItemType.DISH, DISH_ID)).thenReturn(dish);
        givenCart(dishRow(1L, DISH_ID, 2), setmealRow(2L, 1)); // 19.80 + 39.00
        givenCouponEvaluates("CODE1", 100);

        orderService.create(orderDTOWithCoupon("CODE1"));

        ArgumentCaptor<OrderSnapshotDTO> captor = ArgumentCaptor.forClass(OrderSnapshotDTO.class);
        verify(couponClient).evaluate(eq("CODE1"), captor.capture());
        OrderSnapshotDTO snapshot = captor.getValue();
        assertEquals(SHOP_A, snapshot.getShopId());
        assertEquals(5880, snapshot.getItemsTotal(), "19.80 + 39.00 = 58.80 元 = 5880 分");
        assertEquals(2, snapshot.getLines().size());
        assertEquals(3L, snapshot.getLines().get(0).getCategoryId());
        assertEquals(1980, snapshot.getLines().get(0).getAmount());
    }

    @Test
    @DisplayName("下单前红包评估：用该店铺的购物车构造快照交给红包模块")
    void couponOptions_buildsSnapshotFromCart() {
        givenCart(dishRow(1L, DISH_ID, 2));
        when(couponClient.listOptions(any(OrderSnapshotDTO.class)))
                .thenReturn(java.util.Collections.emptyList());

        orderService.couponOptions(SHOP_A);

        ArgumentCaptor<OrderSnapshotDTO> captor = ArgumentCaptor.forClass(OrderSnapshotDTO.class);
        verify(couponClient).listOptions(captor.capture());
        assertEquals(SHOP_A, captor.getValue().getShopId());
        assertEquals(1980, captor.getValue().getItemsTotal());
    }

    @Test
    @DisplayName("购物车为空时红包评估返回空列表，不问红包模块")
    void couponOptions_emptyWhenCartEmpty() {
        givenCart();

        assertTrue(orderService.couponOptions(SHOP_A).isEmpty());
        verify(couponClient, never()).listOptions(any());
    }

    // ---------------- 订单列表 ----------------

    @Test
    @DisplayName("订单列表只查当前用户的订单")
    void pageByUser_scopesToCurrentUser() {
        givenEmptyPage();

        orderService.pageByUser(new OrderQuery());

        assertTrue(capturedPageSql().contains("user_id"), "订单列表必须限定当前用户");
    }

    @Test
    @DisplayName("按状态过滤订单")
    void pageByUser_filtersByStatus() {
        givenEmptyPage();
        OrderQuery query = new OrderQuery();
        query.setStatus(OrderStatus.PENDING_DISPATCH);

        orderService.pageByUser(query);

        assertTrue(capturedPageSql().contains("status"), "传了状态就应带上 status 条件");
    }

    @Test
    @DisplayName("不传状态时查全部，不加 status 条件")
    void pageByUser_omitsStatusWhenNull() {
        givenEmptyPage();

        orderService.pageByUser(new OrderQuery());

        assertFalse(capturedPageSql().contains("status"), "未传状态不应凭空加条件");
    }

    @Test
    @DisplayName("按店铺过滤订单")
    void pageByUser_filtersByShop() {
        givenEmptyPage();
        OrderQuery query = new OrderQuery();
        query.setShopId(SHOP_B);

        orderService.pageByUser(query);

        assertTrue(capturedPageSql().contains("shop_id"));
    }

    @Test
    @DisplayName("未传分页参数时补默认值 page=1、pageSize=10")
    void pageByUser_appliesPagingDefaults() {
        givenEmptyPage();

        orderService.pageByUser(new OrderQuery());

        ArgumentCaptor<Page<Order>> captor = captorOfPage();
        verify(orderMapper).selectPage(captor.capture(), any());
        assertEquals(1, captor.getValue().getCurrent());
        assertEquals(10, captor.getValue().getSize());
    }

    @Test
    @DisplayName("分页参数越界时拒绝，不落到数据库")
    void pageByUser_rejectsOversizedPage() {
        OrderQuery query = new OrderQuery();
        query.setPageSize(101);

        assertThrows(ParamException.class, () -> orderService.pageByUser(query));
        verify(orderMapper, never()).selectPage(any(), any());
    }

    // ---------------- 订单详情 ----------------

    @Test
    @DisplayName("订单详情返回订单本身与全部明细")
    void getDetail_returnsOrderWithDetails() {
        when(orderMapper.selectById(60L)).thenReturn(order(60L, CURRENT_USER));
        when(orderDetailMapper.selectList(any())).thenReturn(Arrays.asList(detail(), detail()));

        OrderDetailVO vo = orderService.getDetail(60L);

        assertEquals(60L, vo.getId());
        assertEquals(2, vo.getDetails().size());
    }

    @Test
    @DisplayName("订单不存在返回 404 语义")
    void getDetail_rejectsMissingOrder() {
        when(orderMapper.selectById(60L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> orderService.getDetail(60L));
    }

    @Test
    @DisplayName("不能查看他人的订单")
    void getDetail_rejectsOtherUsersOrder() {
        when(orderMapper.selectById(60L)).thenReturn(order(60L, OTHER_USER));

        assertThrows(ForbiddenException.class, () -> orderService.getDetail(60L));
        verify(orderDetailMapper, never()).selectList(any());
    }

    // ---------------- CR-9 顾客取消订单 ----------------

    @Test
    @DisplayName("CR-9 取消：待派送订单置为已取消并记录时间与原因")
    void cancel_movesPendingToCancelled() {
        Order order = order(60L, CURRENT_USER);
        when(orderMapper.selectById(60L)).thenReturn(order);
        when(orderMapper.update(any(), any())).thenReturn(1);
        when(orderDetailMapper.selectList(any())).thenReturn(java.util.Collections.emptyList());

        orderService.cancel(60L, "不想要了");

        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).update(captor.capture(), any());
        assertEquals(OrderStatus.CANCELLED, captor.getValue().getStatus());
        assertEquals("不想要了", captor.getValue().getCancelReason());
        assertNotNull(captor.getValue().getCancelledAt());
    }

    @Test
    @DisplayName("CR-9 取消：按明细回补菜品库存，套餐行跳过")
    void cancel_restoresDishStock() {
        Order order = order(60L, CURRENT_USER);
        when(orderMapper.selectById(60L)).thenReturn(order);
        when(orderMapper.update(any(), any())).thenReturn(1);
        OrderDetail setmealLine = new OrderDetail();
        setmealLine.setItemType(ItemType.SETMEAL);
        setmealLine.setSetmealId(SETMEAL_ID);
        setmealLine.setQuantity(1);
        when(orderDetailMapper.selectList(any())).thenReturn(Arrays.asList(detail(), setmealLine));

        orderService.cancel(60L, null);

        verify(shopClient).restoreStock(DISH_ID, 3);
        verify(shopClient, times(1)).restoreStock(any(), anyInt());
        verify(stockReservation).restore(any());
    }

    @Test
    @DisplayName("CR-9 取消：用了红包的订单退券")
    void cancel_releasesCoupon() {
        Order order = order(60L, CURRENT_USER);
        order.setCouponCode("CODE1");
        when(orderMapper.selectById(60L)).thenReturn(order);
        when(orderMapper.update(any(), any())).thenReturn(1);
        when(orderDetailMapper.selectList(any())).thenReturn(java.util.Collections.emptyList());

        orderService.cancel(60L, null);

        verify(couponClient).release("CODE1", 60L);
    }

    @Test
    @DisplayName("CR-9 取消：没用红包的订单不碰红包模块")
    void cancel_skipsCouponWhenNone() {
        Order order = order(60L, CURRENT_USER);
        when(orderMapper.selectById(60L)).thenReturn(order);
        when(orderMapper.update(any(), any())).thenReturn(1);
        when(orderDetailMapper.selectList(any())).thenReturn(java.util.Collections.emptyList());

        orderService.cancel(60L, null);

        verify(couponClient, never()).release(any(), any());
    }

    @Test
    @DisplayName("CR-9 取消：已派送订单不可取消，库存与红包都不动")
    void cancel_rejectsDispatched() {
        Order order = order(60L, CURRENT_USER);
        order.setStatus(OrderStatus.DISPATCHED);
        order.setCouponCode("CODE1");
        when(orderMapper.selectById(60L)).thenReturn(order);

        assertThrows(BusinessException.class, () -> orderService.cancel(60L, null));
        verify(orderMapper, never()).update(any(), any());
        verify(shopClient, never()).restoreStock(any(), anyInt());
        verify(couponClient, never()).release(any(), any());
    }

    @Test
    @DisplayName("CR-9 取消：不能取消他人的订单")
    void cancel_rejectsOtherUser() {
        when(orderMapper.selectById(60L)).thenReturn(order(60L, OTHER_USER));

        assertThrows(ForbiddenException.class, () -> orderService.cancel(60L, null));
        verify(orderMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("CR-9 取消：订单不存在抛 404 语义")
    void cancel_rejectsMissing() {
        when(orderMapper.selectById(60L)).thenReturn(null);
        when(pendingStore.find(60L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> orderService.cancel(60L, null));
    }

    @Test
    @DisplayName("订单尚未落库时取消：回补预扣库存并标记取消，消费者不再落库")
    void cancel_beforePersist_releasesReservation() {
        when(orderMapper.selectById(60L)).thenReturn(null);
        OrderCreatedEvent event = new OrderCreatedEvent();
        event.setOrderId(60L);
        event.setOrderNo("ORD-PENDING");
        event.setUserId(CURRENT_USER);
        event.setReservationId("reservation-9");
        when(pendingStore.find(60L))
                .thenReturn(new OrderPendingStore.PendingOrder("A 店", event));

        orderService.cancel(60L, "不想要了");

        verify(pendingStore).markCancelled("ORD-PENDING");
        verify(stockReservation).release("reservation-9");
        verify(pendingStore).remove(60L);
        verify(orderMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("派送先更新订单时，取消不能再次回补库存或退券")
    void cancel_lostStatusRaceLeavesStockAndCouponUntouched() {
        Order order = order(60L, CURRENT_USER);
        order.setCouponCode("CODE1");
        when(orderMapper.selectById(60L)).thenReturn(order);
        when(orderMapper.update(any(), any())).thenReturn(0);

        assertThrows(BusinessException.class, () -> orderService.cancel(60L, null));

        verify(orderDetailMapper, never()).selectList(any());
        verify(shopClient, never()).restoreStock(anyLong(), anyInt());
        verify(couponClient, never()).release(any(), any());
    }

    @Test
    void walletPaymentHoldsActualPayableForShopOwner() {
        givenCart(dishRow(1L, DISH_ID, 1));
        givenCouponEvaluates("C", 100);
        CreateOrderDTO dto = orderDTOWithCoupon("C");
        dto.setPaymentMethod(2);
        OrderVO result = orderService.create(dto);
        verify(walletClient).payOrderEscrow(new elm.api.dto.EscrowPayment(
                result.getOrderNo(), CURRENT_USER, MERCHANT, new BigDecimal("8.90")));
        assertEquals(2, result.getPaymentMethod());
        assertNotNull(capturedOrder().getPaidAt(), "支付时间随订单快照一起定格");
    }

    @Test
    void defaultAndExplicitThirdPartyPaymentsBypassWallet() {
        givenCart(dishRow(1L, DISH_ID, 1));
        CreateOrderDTO dto = orderDTO(SHOP_A);
        orderService.create(dto);
        dto.setPaymentMethod(1);
        orderService.create(dto);
        org.mockito.Mockito.verifyNoInteractions(walletClient);
    }

    @Test
    void insufficientWalletBalancePropagatesAndCartIsNotCleared() {
        givenCart(dishRow(1L, DISH_ID, 1));
        CreateOrderDTO dto = orderDTO(SHOP_A);
        dto.setPaymentMethod(2);
        doThrow(new BusinessException("钱包可用余额不足")).when(walletClient).payOrderEscrow(any());
        assertEquals("钱包可用余额不足", assertThrows(BusinessException.class, () -> orderService.create(dto)).getMessage());
        verify(cartService, never()).clear(anyLong());
    }

    @Test
    void customerMustOwnDispatchedOrderBeforeEscrowCanSettle() {
        Order order = order(60L, OTHER_USER);
        order.setPaymentMethod(2);
        order.setStatus(OrderStatus.DISPATCHED);
        when(orderMapper.selectById(60L)).thenReturn(order);
        assertThrows(ForbiddenException.class, () -> orderService.confirm(60L));
        order.setUserId(CURRENT_USER);
        order.setStatus(OrderStatus.PENDING_DISPATCH);
        assertThrows(BusinessException.class, () -> orderService.confirm(60L));
        order.setStatus(OrderStatus.DISPATCHED);
        when(orderMapper.update(any(), any())).thenReturn(1, 0);
        orderService.confirm(60L);
        assertThrows(BusinessException.class, () -> orderService.confirm(60L));
        verify(walletClient).settleOrderEscrow(new elm.api.dto.EscrowOrder(order.getOrderNo()));
    }

    @Test
    void merchantCompletionAndCustomerCancellationCallCorrectWalletOperation() {
        Order order = order(60L, CURRENT_USER);
        order.setPaymentMethod(2);
        order.setStatus(OrderStatus.DISPATCHED);
        when(orderMapper.selectById(60L)).thenReturn(order);
        when(orderMapper.update(any(), any())).thenReturn(1);
        orderService.complete(MERCHANT, 60L);
        verify(walletClient).settleOrderEscrow(new elm.api.dto.EscrowOrder(order.getOrderNo()));
        order.setStatus(OrderStatus.PENDING_DISPATCH);
        orderService.cancel(60L, null);
        verify(walletClient).refundOrderEscrow(new elm.api.dto.EscrowOrder(order.getOrderNo()));
    }

    // ---------------- 测试夹具 ----------------

    private CreateOrderDTO orderDTO(Long shopId) {
        CreateOrderDTO dto = new CreateOrderDTO();
        dto.setShopId(shopId);
        dto.setAddressId(ADDRESS_ID);
        dto.setRemark("不要辣");
        return dto;
    }

    private void givenShopFees(long shopId, String minOrder, String deliveryFee) {
        ShopTradeSnapshotDTO shop = openShop(shopId);
        shop.setMinOrderAmount(new BigDecimal(minOrder));
        shop.setDeliveryFee(new BigDecimal(deliveryFee));
        when(shopClient.shop(shopId)).thenReturn(shop);
    }

    private CreateOrderDTO orderDTOWithCoupon(String code) {
        CreateOrderDTO dto = orderDTO(SHOP_A);
        dto.setCouponCode(code);
        return dto;
    }

    /** 红包模块对该券的评估与核销都返回给定优惠额（分） */
    private void givenCouponEvaluates(String code, long discountCents) {
        CouponEvaluationDTO option = new CouponEvaluationDTO(code, discountCents);
        when(couponClient.evaluate(eq(code), any(OrderSnapshotDTO.class))).thenReturn(option);
        when(couponClient.use(eq(code), any(OrderSnapshotDTO.class), any()))
                .thenReturn(discountCents);
    }

    private void givenCart(ShoppingCartItem... rows) {
        when(cartService.listByShop(anyLong())).thenReturn(Arrays.asList(rows));
        when(cartService.lockForCheckout(anyLong())).thenReturn(Arrays.asList(rows));
    }

    private void givenEmptyPage() {
        when(orderMapper.selectPage(any(), any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private ShopTradeSnapshotDTO openShop(long id) {
        ShopTradeSnapshotDTO shop = new ShopTradeSnapshotDTO();

        shop.setShopName("店铺" + id);
        shop.setMerchantId(MERCHANT);

        return shop;
    }

    private AddressSnapshotDTO address() {
        AddressSnapshotDTO book = new AddressSnapshotDTO();

        book.setConsignee("张三");
        book.setPhone("13800138000");
        book.setRegion("浙江省杭州市西湖区");
        book.setAddressDetail("文一西路 100 号");
        return book;
    }

    private ItemPriceSnapshotDTO dish(long id, String name, String price) {
        ItemPriceSnapshotDTO dish = new ItemPriceSnapshotDTO();
        dish.setId(id);
        dish.setShopId(SHOP_A);
        dish.setName(name);
        dish.setPrice(new BigDecimal(price));
        dish.setStock(100);
        dish.setStatus(1);
        return dish;
    }

    private ItemPriceSnapshotDTO setmeal() {
        ItemPriceSnapshotDTO setmeal = new ItemPriceSnapshotDTO();
        setmeal.setId(SETMEAL_ID);
        setmeal.setShopId(SHOP_A);
        setmeal.setName("双人餐");
        setmeal.setPrice(new BigDecimal("39.00"));
        setmeal.setStatus(1);
        return setmeal;
    }

    private ShoppingCartItem dishRow(long id, long dishId, int quantity) {
        ShoppingCartItem row = new ShoppingCartItem();
        row.setId(id);
        row.setUserId(CURRENT_USER);
        row.setShopId(SHOP_A);
        row.setItemType(ItemType.DISH);
        row.setDishId(dishId);
        row.setQuantity(quantity);
        row.setCreatedAt(LocalDateTime.now());
        return row;
    }

    private ShoppingCartItem setmealRow(long id, int quantity) {
        ShoppingCartItem row = dishRow(id, DISH_ID, quantity);
        row.setItemType(ItemType.SETMEAL);
        row.setDishId(null);
        row.setSetmealId(SETMEAL_ID);
        return row;
    }

    private Order order(long id, long userId) {
        Order order = new Order();
        order.setId(id);
        order.setOrderNo("NO" + id);
        order.setUserId(userId);
        order.setShopId(SHOP_A);
        order.setStatus(OrderStatus.PENDING_DISPATCH);
        order.setAmount(new BigDecimal("29.70"));
        return order;
    }

    private OrderDetail detail() {
        OrderDetail detail = new OrderDetail();
        detail.setItemType(ItemType.DISH);
        detail.setDishId(DISH_ID);
        detail.setItemName("宫保鸡丁");
        detail.setUnitPrice(new BigDecimal("9.90"));
        detail.setQuantity(3);
        detail.setAmount(new BigDecimal("29.70"));
        return detail;
    }

    private Order capturedOrder() {
        List<OrderCreatedEvent> events = publishedEvents;
        OrderCreatedEvent event = events.get(events.size() - 1);
        Order order = new Order();
        order.setId(event.getOrderId());
        order.setOrderNo(event.getOrderNo());
        order.setUserId(event.getUserId());
        order.setShopId(event.getShopId());
        order.setAddressBookId(event.getAddressBookId());
        order.setStatus(event.getStatus());
        order.setPaymentMethod(event.getPaymentMethod());
        order.setAmount(event.getAmount());
        order.setCouponCode(event.getCouponCode());
        order.setDiscountAmount(event.getDiscountAmount());
        order.setDeliveryFee(event.getDeliveryFee());
        order.setPointCount(event.getPointCount());
        order.setPointDiscountAmount(event.getPointDiscountAmount());
        order.setPayableAmount(event.getPayableAmount());
        order.setRemark(event.getRemark());
        order.setConsignee(event.getConsignee());
        order.setPhone(event.getPhone());
        order.setRegion(event.getRegion());
        order.setAddressDetail(event.getAddressDetail());
        order.setPaidAt(event.getPaidAt() == null ? null : java.time.LocalDateTime.parse(event.getPaidAt()));
        order.setCreatedAt(
                event.getCreatedAt() == null ? null : java.time.LocalDateTime.parse(event.getCreatedAt()));
        return order;
    }

    private List<OrderDetail> capturedDetails() {
        OrderCreatedEvent event = publishedEvents.get(publishedEvents.size() - 1);
        return event.getLines().stream()
                .map(
                        line -> {
                            OrderDetail detail = new OrderDetail();
                            detail.setOrderId(event.getOrderId());
                            detail.setDishId(line.getDishId());
                            detail.setSetmealId(line.getSetmealId());
                            detail.setItemType(line.getItemType());
                            detail.setItemName(line.getItemName());
                            detail.setItemImage(line.getItemImage());
                            detail.setDishFlavor(line.getDishFlavor());
                            detail.setUnitPrice(line.getUnitPrice());
                            detail.setQuantity(line.getQuantity());
                            detail.setAmount(line.getAmount());
                            return detail;
                        })
                .toList();
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<Page<Order>> captorOfPage() {
        return ArgumentCaptor.forClass(Page.class);
    }

    @SuppressWarnings("unchecked")
    private String capturedPageSql() {
        ArgumentCaptor<LambdaQueryWrapper<Order>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(orderMapper).selectPage(any(), captor.capture());
        return captor.getValue().getTargetSql();
    }

    // ---------------- 商家侧订单管理 ----------------

    private static final long MERCHANT = 88L;

    @Test
    @DisplayName("商家订单列表：归属校验通过后按店铺查订单")
    void pageByShop_scopesToShop() {
        givenEmptyPage();

        orderService.pageByShop(MERCHANT, SHOP_A, new OrderQuery());

        verify(shopClient, times(1)).assertOwnedBy(SHOP_A, MERCHANT);
        assertTrue(capturedPageSql().contains("shop_id"));
    }

    @Test
    @DisplayName("商家订单列表：店铺不属于该商家时拒绝")
    void pageByShop_rejectsForeignShop() {
        doThrow(new ForbiddenException("无权操作该店铺")).when(shopClient).assertOwnedBy(SHOP_A, MERCHANT);

        assertThrows(
                ForbiddenException.class,
                () -> orderService.pageByShop(MERCHANT, SHOP_A, new OrderQuery()));
        verify(orderMapper, never()).selectPage(any(), any());
    }

    @Test
    @DisplayName("商家订单列表：未传 shopId 时抛参数异常")
    void pageByShop_rejectsNullShopId() {
        assertThrows(
                ParamException.class,
                () -> orderService.pageByShop(MERCHANT, null, new OrderQuery()));
        verify(orderMapper, never()).selectPage(any(), any());
    }

    @Test
    @DisplayName("商家派送：待派送订单被置为已派送")
    void dispatch_movesPendingToDispatched() {
        Order order = order(60L, CURRENT_USER);
        order.setShopId(SHOP_A);
        order.setStatus(OrderStatus.PENDING_DISPATCH);
        when(orderMapper.selectById(60L)).thenReturn(order);
        when(orderMapper.update(any(), any())).thenReturn(1);

        orderService.dispatch(MERCHANT, 60L);

        verify(shopClient, times(1)).assertOwnedBy(SHOP_A, MERCHANT);
        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).update(captor.capture(), any());
        assertEquals(OrderStatus.DISPATCHED, captor.getValue().getStatus());
    }

    @Test
    @DisplayName("商家派送：订单不存在时抛 404 语义")
    void dispatch_rejectsMissingOrder() {
        when(orderMapper.selectById(60L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> orderService.dispatch(MERCHANT, 60L));
        verify(orderMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("商家派送：订单不属于该商家时拒绝")
    void dispatch_rejectsForeignShop() {
        Order order = order(60L, OTHER_USER);
        order.setShopId(SHOP_B);
        when(orderMapper.selectById(60L)).thenReturn(order);
        doThrow(new ForbiddenException("无权操作该店铺")).when(shopClient).assertOwnedBy(SHOP_B, MERCHANT);

        assertThrows(ForbiddenException.class, () -> orderService.dispatch(MERCHANT, 60L));
        verify(orderMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("商家派送：订单状态不是待派送时拒绝")
    void dispatch_rejectsWrongStatus() {
        Order order = order(60L, CURRENT_USER);
        order.setShopId(SHOP_A);
        order.setStatus(OrderStatus.DISPATCHED);
        when(orderMapper.selectById(60L)).thenReturn(order);

        assertThrows(BusinessException.class, () -> orderService.dispatch(MERCHANT, 60L));
        verify(orderMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("商家完成：已派送订单被置为已完成")
    void complete_movesDispatchedToCompleted() {
        Order order = order(60L, CURRENT_USER);
        order.setShopId(SHOP_A);
        order.setStatus(OrderStatus.DISPATCHED);
        when(orderMapper.selectById(60L)).thenReturn(order);
        when(orderMapper.update(any(), any())).thenReturn(1);

        orderService.complete(MERCHANT, 60L);

        verify(shopClient, times(1)).assertOwnedBy(SHOP_A, MERCHANT);
        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).update(captor.capture(), any());
        assertEquals(OrderStatus.COMPLETED, captor.getValue().getStatus());
    }

    @Test
    @DisplayName("商家完成：订单状态不是已派送时拒绝")
    void complete_rejectsWrongStatus() {
        Order order = order(60L, CURRENT_USER);
        order.setShopId(SHOP_A);
        order.setStatus(OrderStatus.PENDING_DISPATCH);
        when(orderMapper.selectById(60L)).thenReturn(order);

        assertThrows(BusinessException.class, () -> orderService.complete(MERCHANT, 60L));
        verify(orderMapper, never()).update(any(), any());
    }
}
