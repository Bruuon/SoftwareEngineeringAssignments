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
import org.springframework.http.MediaType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 订单集成测试。覆盖库存真实扣减、跨店结算、登录态贯穿、数据隔离——
 * 全是 mock 环境下无法证明的性质。事务回滚见 OrderRollbackIT（需要定制容器）。
 */
@DisplayName("订单集成测试")
class OrderIT extends IntegrationTestBase {

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private ShoppingCartItemMapper cartItemMapper;

    @Autowired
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
    @DisplayName("下单真实扣减菜品库存")
    void create_deductsStock() throws Exception {
        addToCart(alice, dishA1, 3);

        placeOrder(alice, shopA).andExpect(status().isCreated());

        assertEquals(7, dishMapper.selectById(dishA1.getId()).getStock(), "10 - 3 = 7");
    }

    @Test
    @DisplayName("库存不足时订单、明细均不落库且库存不变")
    void create_outOfStock_leavesAllTablesUnchanged() throws Exception {
        // 加购时库存充足，下单前被别人买走——这才是真实的库存不足场景。
        // 反过来先改库存再加购会在加购那步就被拦下，测不到下单。
        addToCart(alice, dishA1, 3);
        dishA1.setStock(2);
        dishMapper.updateById(dishA1);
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

    // ---------------- 起送价与配送费 ----------------

    @Test
    @DisplayName("店铺配了起送价与配送费：不够起送 409，够了应付含配送费")
    void create_appliesShopFees() throws Exception {
        shopA.setMinOrderAmount(new java.math.BigDecimal("25.00"));
        shopA.setDeliveryFee(new java.math.BigDecimal("3.00"));
        shopMapper.updateById(shopA);
        addToCart(alice, dishA1, 2);                              // 19.80

        placeOrder(alice, shopA)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("未达起送价，还差 5.20 元"));

        addToCart(alice, dishA2, 1);                              // + 12.00 = 31.80
        placeOrder(alice, shopA)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.deliveryFee").value(3.00))
                .andExpect(jsonPath("$.data.payableAmount").value(34.80));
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
