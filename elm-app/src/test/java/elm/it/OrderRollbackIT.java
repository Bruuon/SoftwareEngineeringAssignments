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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.NestedServletException;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 下单事务原子性。单独成类，因为要往容器里塞一个会故意失败的 OrderDetailMapper。
 *
 * MyBatis 的 Mapper 是 JDK 接口代理，@SpyBean 包不住它，
 * 所以用 @TestConfiguration + @Primary 手写一层代理：第二条明细写入时抛异常，
 * 制造「订单已写、明细写了一半」的现场，验证 @Transactional 把主表和第一条明细都回滚。
 *
 * 本类必须脱离基类的测试事务：否则 Service 的事务会加入测试事务，异常只把它标成
 * rollback-only，要到测试结束才真正回滚，中途读到的仍是未回滚的脏数据。
 * 代价是数据不会自动清理，用 @AfterEach 清表兜底。
 */
@DisplayName("下单事务回滚")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderRollbackIT extends IntegrationTestBase {

    /** 第几次 insert 时炸。0 表示不炸 */
    static final AtomicInteger FAIL_AT_INSERT = new AtomicInteger(0);

    @TestConfiguration
    static class FaultyMapperConfig {

        @Bean
        @Primary
        OrderDetailMapper faultyOrderDetailMapper(
                @Qualifier("orderDetailMapper") OrderDetailMapper real) {
            AtomicInteger inserts = new AtomicInteger();
            return (OrderDetailMapper) Proxy.newProxyInstance(
                    OrderDetailMapper.class.getClassLoader(),
                    new Class<?>[]{OrderDetailMapper.class},
                    (proxy, method, args) -> {
                        if ("insert".equals(method.getName())
                                && inserts.incrementAndGet() == FAIL_AT_INSERT.get()) {
                            throw new RuntimeException("模拟明细写入失败");
                        }
                        try {
                            return method.invoke(real, args);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                    });
        }
    }

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private OrderDetailMapper orderDetailMapper;

    @Autowired
    private ShoppingCartItemMapper cartItemMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void truncateAll() {
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 0");
        for (String table : new String[]{"order_details", "orders", "shopping_cart_items", "address_books",
                "setmeal_dishes", "setmeals", "dish_flavors", "dishes", "categories", "shops", "merchants", "users"}) {
            jdbcTemplate.execute("TRUNCATE TABLE " + table);
        }
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 1");
    }

    @Test
    @DisplayName("明细插入失败时订单主表回滚且购物车未被清空")
    void create_rollsBackWhenDetailInsertFails() throws Exception {
        User alice = newUser("13800000001");
        Merchant merchant = newMerchant("13900000001");
        Shop shop = newOpenShop(merchant, "A 店");
        Category category = newCategory(shop);
        Dish dish1 = newDish(shop, category, "宫保鸡丁", "9.90", 10);
        Dish dish2 = newDish(shop, category, "麻婆豆腐", "12.00", 10);
        AddressBook address = newAddress(alice);
        addToCart(alice, dish1);
        addToCart(alice, dish2);
        long ordersBefore = orderMapper.selectCount(null);
        long detailsBefore = orderDetailMapper.selectCount(null);

        FAIL_AT_INSERT.set(2);
        try {
            // 未被 GlobalExceptionHandler 接住的 RuntimeException，MockMvc 会原样抛出（真实 Tomcat 里是 500）
            NestedServletException thrown = assertThrows(NestedServletException.class, () ->
                    mockMvc.perform(post("/api/v1/orders")
                            .session(sessionOf(alice))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"shopId\":" + shop.getId() + ",\"addressId\":" + address.getId() + "}")));
            assertTrue(thrown.getCause().getMessage().contains("模拟明细写入失败"));
        } finally {
            FAIL_AT_INSERT.set(0);
        }

        assertEquals(ordersBefore, orderMapper.selectCount(null).longValue(), "订单主表必须回滚");
        assertEquals(detailsBefore, orderDetailMapper.selectCount(null).longValue(), "已写入的第一条明细必须回滚");
        assertEquals(2, cartItemMapper.selectCount(
                new LambdaQueryWrapper<ShoppingCartItem>().eq(ShoppingCartItem::getUserId, alice.getId())),
                "购物车不能被清空");
        assertEquals(10, dishMapper.selectById(dish1.getId()).getStock(), "已扣的库存必须回滚");
    }

    private void addToCart(User user, Dish dish) throws Exception {
        mockMvc.perform(post("/api/v1/cart-items")
                        .session(sessionOf(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemType\":1,\"productId\":" + dish.getId() + ",\"quantity\":1}"))
                .andExpect(status().isCreated());
    }
}
