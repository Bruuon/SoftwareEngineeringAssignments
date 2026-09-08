package elm.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import elm.common.BaseContext;
import elm.common.ItemType;
import elm.common.LoginUser;
import elm.common.OrderStatus;
import elm.common.ShopStatus;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.CreateOrderDTO;
import elm.dto.OrderQuery;
import elm.entity.AddressBook;
import elm.entity.Dish;
import elm.entity.Order;
import elm.entity.OrderDetail;
import elm.entity.Setmeal;
import elm.entity.Shop;
import elm.entity.ShoppingCartItem;
import elm.mapper.OrderDetailMapper;
import elm.mapper.OrderMapper;
import elm.service.impl.OrderServiceImpl;
import elm.vo.OrderDetailVO;
import elm.vo.OrderVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 订单服务单元测试。所有外部依赖均被 mock，不加载 Spring 容器。
 *
 * 两条主线：
 * 一是金额必须全程 BigDecimal——reggie 原版用 AtomicInteger 累加并 intValue()，
 * 单价 9.90 买 3 份会记成 29 元，是用户直接感知的资损；
 * 二是跨店结算——购物车允许跨店，下单只能结算并清空指定店铺的行，
 * 沿用原版那句无条件的 remove 会把用户在别家店挑好的商品一起清掉。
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

    @Mock
    private OrderMapper orderMapper;

    @Mock
    private OrderDetailMapper orderDetailMapper;

    @Mock
    private CartService cartService;

    @Mock
    private ShopService shopService;

    @Mock
    private DishService dishService;

    @Mock
    private SetmealService setmealService;

    @Mock
    private AddressBookService addressBookService;

    @InjectMocks
    private OrderServiceImpl orderService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Order.class);
        TableInfoHelper.initTableInfo(assistant, OrderDetail.class);
    }

    private final java.util.concurrent.atomic.AtomicLong generatedOrderId =
            new java.util.concurrent.atomic.AtomicLong(600L);

    @BeforeEach
    void login() {
        BaseContext.setCurrentUser(new LoginUser(CURRENT_USER, UserRole.CUSTOMER));
        // 真实的 MyBatis-Plus 在 insert 之后会把自增主键回写到实体上，
        // mock 不会，于是明细拿不到 orderId。这里模拟回写，否则测的就不是真实行为。
        when(orderMapper.insert(any(Order.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, Order.class).setId(generatedOrderId.getAndIncrement());
            return 1;
        });
        when(shopService.getById(SHOP_A)).thenReturn(openShop(SHOP_A));
        when(shopService.isAvailable(SHOP_A)).thenReturn(true);
        when(addressBookService.getById(ADDRESS_ID)).thenReturn(address());
        when(dishService.getById(DISH_ID)).thenReturn(dish(DISH_ID, "宫保鸡丁", "9.90"));
        when(dishService.getById(DISH_ID_2)).thenReturn(dish(DISH_ID_2, "鱼香肉丝", "15.50"));
        when(setmealService.getById(SETMEAL_ID)).thenReturn(setmeal());
    }

    @AfterEach
    void logout() {
        BaseContext.remove();
    }

    // ---------------- 下单主流程 ----------------

    @Test
    @DisplayName("下单后订单与明细同时落库")
    void create_insertsOrderAndDetails() {
        givenCart(dishRow(1L, DISH_ID, 1), dishRow(2L, DISH_ID_2, 1));

        orderService.create(orderDTO(SHOP_A));

        verify(orderMapper, times(1)).insert(any(Order.class));
        verify(orderDetailMapper, times(2)).insert(any(OrderDetail.class));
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
        assertTrue(details.stream().allMatch(d -> orderId.equals(d.getOrderId())),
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
    @DisplayName("只结算指定店铺的购物车行")
    void create_settlesOnlyThatShop() {
        givenCart(dishRow(1L, DISH_ID, 1));

        orderService.create(orderDTO(SHOP_A));

        verify(cartService, times(1)).listByShop(SHOP_A);
    }

    @Test
    @DisplayName("订单初始状态为待派送")
    void create_setsStatusPendingDispatch() {
        givenCart(dishRow(1L, DISH_ID, 1));

        orderService.create(orderDTO(SHOP_A));

        assertEquals(OrderStatus.PENDING_DISPATCH, capturedOrder().getStatus(),
                "阶段一不接支付，下单直接进入待派送");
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

        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderMapper, times(2)).insert(captor.capture());
        assertNotEquals(captor.getAllValues().get(0).getOrderNo(),
                captor.getAllValues().get(1).getOrderNo());
    }

    // ---------------- 金额 ----------------

    @Test
    @DisplayName("金额保留两位小数，不得截断")
    void create_keepsTwoDecimals() {
        givenCart(dishRow(1L, DISH_ID, 3));

        orderService.create(orderDTO(SHOP_A));

        assertEquals(0, new BigDecimal("29.70").compareTo(capturedOrder().getAmount()),
                "9.90 × 3 应为 29.70，转 int 会变成 29 元，是资损");
    }

    @Test
    @DisplayName("订单金额等于各明细金额之和")
    void create_sumsAllDetails() {
        givenCart(dishRow(1L, DISH_ID, 2), dishRow(2L, DISH_ID_2, 1));

        orderService.create(orderDTO(SHOP_A));

        assertEquals(0, new BigDecimal("35.30").compareTo(capturedOrder().getAmount()),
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
        verify(orderMapper, never()).insert(any());
    }

    @Test
    @DisplayName("未指定收货地址时拒绝下单")
    void create_rejectsNullAddressBookId() {
        CreateOrderDTO dto = orderDTO(SHOP_A);
        dto.setAddressBookId(null);

        assertThrows(ParamException.class, () -> orderService.create(dto));
        verify(orderMapper, never()).insert(any());
    }

    // ---------------- 业务规则 ----------------

    @Test
    @DisplayName("该店铺购物车为空时不能下单")
    void create_rejectsEmptyCart() {
        givenCart();

        assertThrows(BusinessException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderMapper, never()).insert(any());
    }

    @Test
    @DisplayName("购物车查询返回 null 时抛业务异常而不是空指针")
    void create_rejectsNullCart() {
        when(cartService.listByShop(anyLong())).thenReturn(null);

        assertThrows(BusinessException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderMapper, never()).insert(any());
    }

    @Test
    @DisplayName("店铺临时闭店时不能下单")
    void create_rejectsClosedShop() {
        // 能否下单由 ShopService 统一判定，订单不自己重写一遍规则
        doThrow(new BusinessException("该店铺临时闭店中，不可下单"))
                .when(shopService).assertShopAvailable(SHOP_A);
        givenCart(dishRow(1L, DISH_ID, 1));

        assertThrows(BusinessException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderMapper, never()).insert(any());
    }

    @Test
    @DisplayName("下单前调用店铺可用性校验，不自行判定店铺状态")
    void create_delegatesShopCheck() {
        givenCart(dishRow(1L, DISH_ID, 1));

        orderService.create(orderDTO(SHOP_A));

        verify(shopService, times(1)).assertShopAvailable(SHOP_A);
    }

    @Test
    @DisplayName("对每一项菜品明细扣减库存，数量与明细一致")
    void create_deductsStockForEachDish() {
        givenCart(dishRow(1L, DISH_ID, 3), dishRow(2L, DISH_ID_2, 2));

        orderService.create(orderDTO(SHOP_A));

        verify(dishService, times(1)).deductStock(DISH_ID, 3);
        verify(dishService, times(1)).deductStock(DISH_ID_2, 2);
    }

    @Test
    @DisplayName("套餐不扣库存")
    void create_skipsStockForSetmeal() {
        givenCart(setmealRow(1L, 2));

        orderService.create(orderDTO(SHOP_A));

        verify(dishService, never()).deductStock(anyLong(), anyInt());
        verify(orderMapper, times(1)).insert(any(Order.class));
    }

    @Test
    @DisplayName("库存不足时异常向外传播，订单与明细都不落库")
    void create_propagatesOutOfStock() {
        givenCart(dishRow(1L, DISH_ID, 3));
        doThrow(new BusinessException("库存不足")).when(dishService).deductStock(anyLong(), anyInt());

        assertThrows(BusinessException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderMapper, never()).insert(any());
        verify(orderDetailMapper, never()).insert(any());
    }

    // ---------------- 权限与存在性 ----------------

    @Test
    @DisplayName("收货地址不存在时不能下单")
    void create_propagatesMissingAddress() {
        givenCart(dishRow(1L, DISH_ID, 1));
        when(addressBookService.getById(ADDRESS_ID)).thenThrow(new NotFoundException("地址不存在"));

        assertThrows(NotFoundException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderMapper, never()).insert(any());
    }

    @Test
    @DisplayName("不能使用他人的收货地址下单")
    void create_propagatesForbiddenAddress() {
        givenCart(dishRow(1L, DISH_ID, 1));
        when(addressBookService.getById(ADDRESS_ID))
                .thenThrow(new ForbiddenException("无权使用他人的收货地址"));

        assertThrows(ForbiddenException.class, () -> orderService.create(orderDTO(SHOP_A)));
        verify(orderMapper, never()).insert(any());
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

    // ---------------- 测试夹具 ----------------

    private CreateOrderDTO orderDTO(Long shopId) {
        CreateOrderDTO dto = new CreateOrderDTO();
        dto.setShopId(shopId);
        dto.setAddressBookId(ADDRESS_ID);
        dto.setRemark("不要辣");
        return dto;
    }

    private void givenCart(ShoppingCartItem... rows) {
        when(cartService.listByShop(anyLong())).thenReturn(Arrays.asList(rows));
    }

    private void givenEmptyPage() {
        when(orderMapper.selectPage(any(), any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Shop openShop(long id) {
        Shop shop = new Shop();
        shop.setId(id);
        shop.setShopName("店铺" + id);
        shop.setAuditStatus(ShopStatus.AUDIT_APPROVED);
        shop.setPlatformStatus(ShopStatus.PLATFORM_ENABLED);
        shop.setBusinessStatus(ShopStatus.BUSINESS_OPEN);
        return shop;
    }

    private AddressBook address() {
        AddressBook book = new AddressBook();
        book.setId(ADDRESS_ID);
        book.setUserId(CURRENT_USER);
        book.setConsignee("张三");
        book.setPhone("13800138000");
        book.setRegion("浙江省杭州市西湖区");
        book.setAddressDetail("文一西路 100 号");
        return book;
    }

    private Dish dish(long id, String name, String price) {
        Dish dish = new Dish();
        dish.setId(id);
        dish.setShopId(SHOP_A);
        dish.setName(name);
        dish.setPrice(new BigDecimal(price));
        dish.setStock(100);
        dish.setStatus(1);
        return dish;
    }

    private Setmeal setmeal() {
        Setmeal setmeal = new Setmeal();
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
        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).insert(captor.capture());
        return captor.getValue();
    }

    private List<OrderDetail> capturedDetails() {
        ArgumentCaptor<OrderDetail> captor = ArgumentCaptor.forClass(OrderDetail.class);
        verify(orderDetailMapper, org.mockito.Mockito.atLeastOnce()).insert(captor.capture());
        return captor.getAllValues();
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
}
