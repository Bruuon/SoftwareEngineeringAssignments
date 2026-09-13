package elm.it;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.entity.AddressBook;
import elm.entity.Category;
import elm.entity.Dish;
import elm.entity.Merchant;
import elm.entity.Order;
import elm.entity.OrderDetail;
import elm.entity.Shop;
import elm.entity.ShoppingCartItem;
import elm.entity.User;
import elm.mapper.OrderDetailMapper;
import elm.mapper.OrderMapper;
import elm.mapper.ShoppingCartItemMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 订单集成测试。覆盖事务原子性、库存真实扣减、跨店结算、登录态贯穿、数据隔离——
 * 全是 mock 环境下无法证明的性质。
 */
@DisplayName("订单集成测试")
class OrderIT extends IntegrationTestBase {

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private ShoppingCartItemMapper cartItemMapper;

    /** 用 spy 而不是 mock：默认走真实落库，只在需要制造失败的用例里改行为 */
    @SpyBean
    private OrderDetailMapper orderDetailMapper;

    private User alice;
    private User bob;
    private Shop shopA;
    private Shop shopB;
    private Dish dishA1;
    private Dish dishA2;
    private Dish dishB;
    private AddressBook aliceAddress;

    @BeforeEach
    void seed() {
        alice = newUser("13800000001");
        bob = newUser("13800000002");
        Merchant merchant = newMerchant("13900000001");
        shopA = newOpenShop(merchant, "A 店");
        shopB = newOpenShop(merchant, "B 店");
        Category catA = newCategory(shopA);
        Category catB = newCategory(shopB);
        dishA1 = newDish(shopA, catA, "宫保鸡丁", "9.90", 10);
        dishA2 = newDish(shopA, catA, "麻婆豆腐", "12.00", 10);
        dishB = newDish(shopB, catB, "鱼香肉丝", "15.50", 10);
        aliceAddress = newAddress(alice);
    }

    @Test
    @DisplayName("下单成功后本店购物车清空，明细条数与本店项数一致")
    void create_clearsCartAndWritesDetails() throws Exception {
        addToCart(alice, dishA1, 1);
        addToCart(alice, dishA2, 1);

        placeOrder(alice, shopA).andExpect(status().isCreated());

        assertEquals(2, detailCount(alice));
        assertEquals(0, cartOf(alice).size(), "下单后本店购物车应清空");
    }

    @Test
    @DisplayName("跨店购物车下单后另一店铺的行仍留在车里")
    void create_crossShop_keepsOtherShopCart() throws Exception {
        addToCart(alice, dishA1, 1);
        addToCart(alice, dishA2, 1);
        addToCart(alice, dishB, 1);

        placeOrder(alice, shopA).andExpect(status().isCreated());

        assertEquals(2, detailCount(alice), "只结算 A 店的两项");
        List<ShoppingCartItem> left = cartOf(alice);
        assertEquals(1, left.size(), "B 店的行不能被误清");
        assertEquals(shopB.getId(), left.get(0).getShopId());
    }

    @Test
    @DisplayName("明细插入失败时订单主表回滚且购物车未被清空")
    void create_rollsBackWhenDetailInsertFails() throws Exception {
        addToCart(alice, dishA1, 1);
        addToCart(alice, dishA2, 1);
        long ordersBefore = orderCount();

        // 第一条明细正常写入，第二条炸掉——制造「写了一半」的现场
        AtomicInteger calls = new AtomicInteger();
        doAnswer(invocation -> {
            if (calls.incrementAndGet() == 2) {
                throw new RuntimeException("模拟明细写入失败");
            }
            return invocation.callRealMethod();
        }).when(orderDetailMapper).insert(any(OrderDetail.class));

        placeOrder(alice, shopA).andExpect(status().is5xxServerError());

        assertEquals(ordersBefore, orderCount(), "订单主表必须回滚");
        assertEquals(0, detailCount(alice), "已写入的第一条明细必须回滚");
        assertEquals(2, cartOf(alice).size(), "购物车不能被清空");
    }

    @Test
    @DisplayName("下单真实扣减菜品库存")
    void create_deductsStock() throws Exception {
        addToCart(alice, dishA1, 3);

        placeOrder(alice, shopA).andExpect(status().isCreated());

        assertEquals(7, dishMapper.selectById(dishA1.getId()).getStock(), "10 - 3 = 7");
    }

    @Test
    @DisplayName("库存不足时订单、明细均不落库且库存不变")
    void create_outOfStock_leavesAllTablesUnchanged() throws Exception {
        dishA1.setStock(2);
        dishMapper.updateById(dishA1);
        addToCart(alice, dishA1, 3);
        long ordersBefore = orderCount();

        placeOrder(alice, shopA).andExpect(status().isConflict());

        assertEquals(ordersBefore, orderCount());
        assertEquals(0, detailCount(alice));
        assertEquals(2, dishMapper.selectById(dishA1.getId()).getStock(), "库存不能被扣");
        assertEquals(1, cartOf(alice).size(), "下单失败购物车要保留");
    }

    @Test
    @DisplayName("未登录直接调用下单接口返回 401 且订单表无新增")
    void create_withoutSession_returns401() throws Exception {
        long ordersBefore = orderCount();

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody(shopA)))
                .andExpect(status().isUnauthorized());

        assertEquals(ordersBefore, orderCount());
    }

    @Test
    @DisplayName("用户只能查到自己的订单")
    void list_showsOnlyOwnOrders() throws Exception {
        AddressBook bobAddress = newAddress(bob);
        addToCart(alice, dishA1, 1);
        addToCart(bob, dishA2, 1);
        placeOrder(alice, shopA).andExpect(status().isCreated());
        placeOrder(bob, shopA, bobAddress).andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/orders").session(sessionOf(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].consignee").value("张三"));
    }

    // ---------------- 辅助 ----------------

    private void addToCart(User user, Dish dish, int quantity) throws Exception {
        mockMvc.perform(post("/api/v1/cart-items")
                        .session(sessionOf(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemType\":1,\"productId\":" + dish.getId() + ",\"quantity\":" + quantity + "}"))
                .andExpect(status().isCreated());
    }

    private org.springframework.test.web.servlet.ResultActions placeOrder(User user, Shop shop) throws Exception {
        return placeOrder(user, shop, aliceAddress);
    }

    private org.springframework.test.web.servlet.ResultActions placeOrder(User user, Shop shop, AddressBook address)
            throws Exception {
        return mockMvc.perform(post("/api/v1/orders")
                .session(sessionOf(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"shopId\":" + shop.getId() + ",\"addressId\":" + address.getId() + "}"));
    }

    private String orderBody(Shop shop) {
        return "{\"shopId\":" + shop.getId() + ",\"addressId\":" + aliceAddress.getId() + "}";
    }

    private long orderCount() {
        return orderMapper.selectCount(null);
    }

    private long detailCount(User user) {
        List<Order> orders = orderMapper.selectList(
                new LambdaQueryWrapper<Order>().eq(Order::getUserId, user.getId()));
        if (orders.isEmpty()) {
            return 0;
        }
        return orderDetailMapper.selectCount(
                new LambdaQueryWrapper<OrderDetail>().in(OrderDetail::getOrderId,
                        orders.stream().map(Order::getId).toArray()));
    }

    private List<ShoppingCartItem> cartOf(User user) {
        return cartItemMapper.selectList(
                new LambdaQueryWrapper<ShoppingCartItem>().eq(ShoppingCartItem::getUserId, user.getId()));
    }
}
