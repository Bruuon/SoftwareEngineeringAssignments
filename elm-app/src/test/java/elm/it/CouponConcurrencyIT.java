package elm.it;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.common.exception.BusinessException;
import elm.coupon.constant.CouponStatus;
import elm.coupon.constant.CouponType;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.service.CouponGrantService;
import elm.entity.AddressBook;
import elm.entity.Category;
import elm.entity.Dish;
import elm.entity.Merchant;
import elm.entity.Order;
import elm.entity.Shop;
import elm.entity.User;
import elm.mapper.OrderMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 红包并发：库存不超发、同一张券不被两单同时核销。
 *
 * 并发线程各自开连接，看不到测试事务里未提交的数据，所以本类脱离测试事务，
 * 用清表收尾。验收 A1 与 F3 落在这里。
 */
@DisplayName("红包并发集成测试")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CouponConcurrencyIT extends IntegrationTestBase {

    @Autowired
    private CouponGrantService grantService;

    @Autowired
    private CouponMapper couponMapper;

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void truncateAll() {
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 0");
        for (String table : new String[]{"coupon_logs", "coupons", "coupon_templates",
                "order_details", "orders", "shopping_cart_items", "address_books",
                "setmeal_dishes", "setmeals", "dish_flavors", "dishes", "categories", "shops", "merchants", "users"}) {
            jdbcTemplate.execute("TRUNCATE TABLE " + table);
        }
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 1");
    }

    @Test
    @DisplayName("库存 5 张、20 人同时领：恰好 5 人成功，库存归零，不多发一张")
    void claim_concurrent_neverOversells() throws Exception {
        CouponTemplate t = newActiveTemplate("限量 5 张", CouponType.NO_THRESHOLD, 500, 0, 5, 1);
        List<User> users = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            users.add(newUser(String.format("1380000%04d", i)));
        }

        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger soldOut = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (User user : users) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    grantService.grantTo(user.getId(), t.getId(), "req-" + user.getId(), "TEST");
                    success.incrementAndGet();
                } catch (BusinessException e) {
                    soldOut.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(5, success.get(), "恰好发出 5 张");
        assertEquals(15, soldOut.get(), "其余 15 人被拒");
        assertEquals(5, couponMapper.selectCount(new LambdaQueryWrapper<Coupon>().eq(Coupon::getTemplateId, t.getId())));
        assertEquals(0, couponTemplateMapper.selectById(t.getId()).getRemainingStock());
    }

    @Test
    @DisplayName("同一张券被两单同时使用：只有一单成功，券只核销一次")
    void use_concurrent_onlyOneOrderWins() throws Exception {
        User alice = newUser("13800000001");
        Merchant merchant = newMerchant("13900000001");
        Shop shopA = newOpenShop(merchant, "A 店");
        Shop shopB = newOpenShop(merchant, "B 店");
        Dish dishA = newDish(shopA, newCategory(shopA), "A 菜", "20.00", 100);
        Dish dishB = newDish(shopB, newCategory(shopB), "B 菜", "20.00", 100);
        AddressBook address = newAddress(alice);
        CouponTemplate t = newActiveTemplate("5 元无门槛", CouponType.NO_THRESHOLD, 500, 0, 10, 1);
        Coupon coupon = grantService.grantTo(alice.getId(), t.getId(), "req-1", "TEST");
        addToCart(alice, dishA);
        addToCart(alice, dishB);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (Shop shop : new Shop[]{shopA, shopB}) {
            futures.add(pool.submit(() -> {
                start.await();
                return mockMvc.perform(post("/api/v1/orders")
                                .session(sessionOf(alice))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"shopId\":" + shop.getId() + ",\"addressId\":" + address.getId()
                                        + ",\"couponCode\":\"" + coupon.getCode() + "\"}"))
                        .andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : futures) {
            statuses.add(f.get(30, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertEquals(1, statuses.stream().filter(s -> s == 201).count(), "恰好一单成功：" + statuses);
        assertEquals(1, statuses.stream().filter(s -> s == 409).count(), "另一单被拒：" + statuses);
        assertEquals(CouponStatus.USED, couponMapper.selectById(coupon.getId()).getStatus());
        assertEquals(1, orderMapper.selectCount(new LambdaQueryWrapper<Order>().eq(Order::getCouponCode, coupon.getCode())),
                "只有一张订单带着这张券");
    }

    private void addToCart(User user, Dish dish) throws Exception {
        mockMvc.perform(post("/api/v1/cart-items")
                        .session(sessionOf(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemType\":1,\"productId\":" + dish.getId() + ",\"quantity\":1}"))
                .andExpect(status().isCreated());
    }
}
