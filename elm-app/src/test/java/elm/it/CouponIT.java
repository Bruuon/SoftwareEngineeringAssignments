package elm.it;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.coupon.constant.CouponAction;
import elm.coupon.constant.CouponStatus;
import elm.coupon.constant.CouponType;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponLog;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.event.NewUserPackListener;
import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.service.CouponGrantService;
import elm.coupon.service.CouponRecallService;
import elm.coupon.service.impl.CouponRecallServiceImpl;
import elm.entity.AddressBook;
import elm.entity.Category;
import elm.entity.Dish;
import elm.entity.Merchant;
import elm.entity.Order;
import elm.entity.Shop;
import elm.entity.User;
import elm.mapper.OrderMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 红包集成测试：领取 → 评估 → 带券下单 → 流水，全链路真打数据库。
 * 并发场景在 CouponConcurrencyIT，那里不能跑在测试事务里。
 */
@DisplayName("红包集成测试")
class CouponIT extends IntegrationTestBase {

    @Autowired
    private CouponMapper couponMapper;

    @Autowired
    private CouponLogMapper couponLogMapper;

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private NewUserPackListener newUserPackListener;

    @Autowired
    private CouponGrantService grantService;

    @Autowired
    private CouponRecallService recallService;

    @Autowired
    private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    private User alice;
    private Shop shopA;
    private Dish dish990;      // 9.90
    private Dish dish1550;     // 15.50
    private AddressBook address;
    private CouponTemplate full30minus12;

    @BeforeEach
    void seed() {
        alice = newUser("13800000001");
        Merchant merchant = newMerchant("13900000001");
        shopA = newOpenShop(merchant, "A 店");
        Category cat = newCategory(shopA);
        dish990 = newDish(shopA, cat, "宫保鸡丁", "9.90", 100);
        dish1550 = newDish(shopA, cat, "鱼香肉丝", "15.50", 100);
        address = newAddress(alice);
        full30minus12 = newActiveTemplate("满 30 减 12", CouponType.FULL_REDUCTION, 1200, 3000, 100, 1);
    }

    @AfterEach
    void resetListener() {
        newUserPackListener.setTemplateIds(Collections.emptyList());
    }

    // ---------------- 领取 ----------------

    @Test
    @DisplayName("领取成功：券落库、库存减一、写 GRANT 流水、响应不含内部字段")
    void claim_writesCouponStockAndLog() throws Exception {
        mockMvc.perform(post("/api/v1/coupons/claims")
                        .session(sessionOf(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"templateId\":" + full30minus12.getId() + ",\"requestId\":\"req-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.faceValue").value(12.00))
                .andExpect(jsonPath("$.data.status").value(CouponStatus.UNUSED))
                .andExpect(jsonPath("$.data.id").doesNotExist());

        List<Coupon> coupons = couponsOf(alice);
        assertEquals(1, coupons.size());
        assertEquals(99, couponTemplateMapper.selectById(full30minus12.getId()).getRemainingStock());
        List<CouponLog> logs = logsOf(coupons.get(0));
        assertEquals(1, logs.size());
        assertEquals(CouponAction.GRANT, logs.get(0).getAction());
    }

    @Test
    @DisplayName("同一 requestId 重放：返回同一张券，库存只扣一次")
    void claim_sameRequestId_isIdempotent() throws Exception {
        String body = "{\"templateId\":" + full30minus12.getId() + ",\"requestId\":\"req-dup\"}";
        String code1 = claimAndGetCode(alice, body);
        String code2 = claimAndGetCode(alice, body);

        assertEquals(code1, code2);
        assertEquals(1, couponsOf(alice).size());
        assertEquals(99, couponTemplateMapper.selectById(full30minus12.getId()).getRemainingStock());
    }

    @Test
    @DisplayName("每人限领 1 张：第二次不同 requestId 领取返回 409，库存不再扣")
    void claim_overPerUserLimit_returns409() throws Exception {
        claimAndGetCode(alice, "{\"templateId\":" + full30minus12.getId() + ",\"requestId\":\"req-a\"}");

        mockMvc.perform(post("/api/v1/coupons/claims")
                        .session(sessionOf(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"templateId\":" + full30minus12.getId() + ",\"requestId\":\"req-b\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("已达领取上限"));

        assertEquals(99, couponTemplateMapper.selectById(full30minus12.getId()).getRemainingStock());
    }

    @Test
    @DisplayName("注册成功自动发放新人红包包")
    void register_grantsNewUserPack() throws Exception {
        CouponTemplate five = newActiveTemplate("5 元无门槛", CouponType.NO_THRESHOLD, 500, 0, 100, 1);
        newUserPackListener.setTemplateIds(Arrays.asList(full30minus12.getId(), five.getId()));

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800009999\",\"password\":\"123456\",\"nickname\":\"新人\"}"))
                .andExpect(status().isCreated());

        User newcomer = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getPhone, "13800009999"));
        assertNotNull(newcomer);
        assertEquals(2, couponsOf(newcomer).size(), "两个模板各发一张");
        assertEquals(99, couponTemplateMapper.selectById(five.getId()).getRemainingStock());
    }

    // ---------------- 评估 ----------------

    @Test
    @DisplayName("下单前评估随购物车变化：未达门槛给出还差多少，加够后变可用")
    void couponOptions_reflectsCart() throws Exception {
        claimAndGetCode(alice, "{\"templateId\":" + full30minus12.getId() + ",\"requestId\":\"req-1\"}");
        addToCart(alice, dish990, 2);                       // 19.80 < 30

        mockMvc.perform(get("/api/v1/orders/coupon-options")
                        .param("shopId", String.valueOf(shopA.getId()))
                        .session(sessionOf(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].usable").value(false))
                .andExpect(jsonPath("$.data[0].reason").value("还差 10.20 元可用"));

        addToCart(alice, dish1550, 1);                      // 35.30 ≥ 30

        mockMvc.perform(get("/api/v1/orders/coupon-options")
                        .param("shopId", String.valueOf(shopA.getId()))
                        .session(sessionOf(alice)))
                .andExpect(jsonPath("$.data[0].usable").value(true))
                .andExpect(jsonPath("$.data[0].discount").value(12.00));
    }

    @Test
    @DisplayName("过期的券：待使用 Tab 不出现，已失效 Tab 出现，下单页标记不可用")
    void expiredCoupon_isLazilyExpired() throws Exception {
        String code = claimAndGetCode(alice, "{\"templateId\":" + full30minus12.getId() + ",\"requestId\":\"req-1\"}");
        Coupon coupon = couponsOf(alice).get(0);
        coupon.setValidTo(LocalDateTime.now().minusMinutes(1));
        couponMapper.updateById(coupon);
        addToCart(alice, dish1550, 3);

        mockMvc.perform(get("/api/v1/coupons").param("tab", "unused").session(sessionOf(alice)))
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/coupons").param("tab", "expired").session(sessionOf(alice)))
                .andExpect(jsonPath("$.data[0].code").value(code))
                .andExpect(jsonPath("$.data[0].status").value(CouponStatus.EXPIRED));
        mockMvc.perform(get("/api/v1/orders/coupon-options")
                        .param("shopId", String.valueOf(shopA.getId())).session(sessionOf(alice)))
                .andExpect(jsonPath("$.data[0].usable").value(false))
                .andExpect(jsonPath("$.data[0].reason").value("红包已过期"));
    }

    // ---------------- 带券下单 ----------------

    @Test
    @DisplayName("带券下单：订单记录优惠与应付，券核销并关联订单，流水多一条 USE")
    void order_withCoupon_settlesAndLogs() throws Exception {
        String code = claimAndGetCode(alice, "{\"templateId\":" + full30minus12.getId() + ",\"requestId\":\"req-1\"}");
        addToCart(alice, dish990, 2);
        addToCart(alice, dish1550, 1);                      // 35.30

        mockMvc.perform(post("/api/v1/orders")
                        .session(sessionOf(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody(code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.amount").value(35.30))
                .andExpect(jsonPath("$.data.discountAmount").value(12.00))
                .andExpect(jsonPath("$.data.payableAmount").value(23.30));

        Order order = orderMapper.selectList(new LambdaQueryWrapper<Order>().eq(Order::getUserId, alice.getId())).get(0);
        assertEquals(0, new BigDecimal("23.30").compareTo(order.getPayableAmount()));
        assertEquals(code, order.getCouponCode());

        Coupon coupon = couponsOf(alice).get(0);
        assertEquals(CouponStatus.USED, coupon.getStatus());
        assertEquals(order.getId(), coupon.getOrderId());

        List<CouponLog> logs = logsOf(coupon);
        assertEquals(2, logs.size(), "GRANT + USE");
        CouponLog use = logs.stream().filter(l -> CouponAction.USE.equals(l.getAction())).findFirst().orElseThrow(AssertionError::new);
        // CR-1 费用分摊：12 元优惠 → 商家 5 元、平台 7 元
        assertEquals(500L, use.getMerchantShare());
        assertEquals(700L, use.getPlatformShare());
        assertEquals("ORDER:" + order.getId(), use.getSource());
    }

    @Test
    @DisplayName("券未达门槛时下单返回 409，订单、库存、券状态全部不变")
    void order_withUnusableCoupon_writesNothing() throws Exception {
        String code = claimAndGetCode(alice, "{\"templateId\":" + full30minus12.getId() + ",\"requestId\":\"req-1\"}");
        addToCart(alice, dish990, 2);                       // 19.80 < 30

        mockMvc.perform(post("/api/v1/orders")
                        .session(sessionOf(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody(code)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("还差 10.20 元可用"));

        assertEquals(0, orderMapper.selectCount(new LambdaQueryWrapper<Order>().eq(Order::getUserId, alice.getId())));
        assertEquals(100, dishMapper.selectById(dish990.getId()).getStock(), "库存不能被扣");
        assertEquals(CouponStatus.UNUSED, couponsOf(alice).get(0).getStatus());
    }

    @Test
    @DisplayName("同一张券用过之后再下单返回 409")
    void order_reusingCoupon_returns409() throws Exception {
        String code = claimAndGetCode(alice, "{\"templateId\":" + full30minus12.getId() + ",\"requestId\":\"req-1\"}");
        addToCart(alice, dish1550, 3);
        mockMvc.perform(post("/api/v1/orders").session(sessionOf(alice))
                        .contentType(MediaType.APPLICATION_JSON).content(orderBody(code)))
                .andExpect(status().isCreated());

        addToCart(alice, dish1550, 3);
        mockMvc.perform(post("/api/v1/orders").session(sessionOf(alice))
                        .contentType(MediaType.APPLICATION_JSON).content(orderBody(code)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("红包已使用"));

        assertEquals(1, orderMapper.selectCount(new LambdaQueryWrapper<Order>().eq(Order::getUserId, alice.getId())));
    }

    // ---------------- CR-2 免配送费券 ----------------

    @Test
    @DisplayName("免配送费券真库走一遍：评估作用于配送费，下单后应付等于商品金额")
    void order_withFreeDeliveryCoupon() throws Exception {
        shopA.setDeliveryFee(new BigDecimal("3.00"));
        shopMapper.updateById(shopA);
        CouponTemplate freeDelivery = newActiveTemplate("满 20 免运费", CouponType.FREE_DELIVERY, 0, 2000, 100, 1);
        String code = claimAndGetCode(alice, "{\"templateId\":" + freeDelivery.getId() + ",\"requestId\":\"req-fd\"}");
        addToCart(alice, dish1550, 2);                            // 31.00

        mockMvc.perform(get("/api/v1/orders/coupon-options")
                        .param("shopId", String.valueOf(shopA.getId())).session(sessionOf(alice)))
                .andExpect(jsonPath("$.data[0].usable").value(true))
                .andExpect(jsonPath("$.data[0].discount").value(3.00))
                .andExpect(jsonPath("$.data[0].target").value("DELIVERY"));

        mockMvc.perform(post("/api/v1/orders").session(sessionOf(alice))
                        .contentType(MediaType.APPLICATION_JSON).content(orderBody(code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.amount").value(31.00))
                .andExpect(jsonPath("$.data.deliveryFee").value(3.00))
                .andExpect(jsonPath("$.data.discountAmount").value(3.00))
                .andExpect(jsonPath("$.data.payableAmount").value(31.00));
    }

    // ---------------- CR-4 任务制膨胀 ----------------

    @Test
    @DisplayName("任务模式真库走一遍：浏览 +2、分享 +3，重复分享 409，面额 5 → 7 → 10")
    void inflate_taskMode_endToEnd() throws Exception {
        CouponTemplate task = newActiveTemplate("任务膨胀券", CouponType.NO_THRESHOLD, 500, 0, 100, 1);
        task.setInflatable(true);
        task.setInflateMode(elm.coupon.constant.InflateMode.TASK);
        task.setInflateTaskRules("{\"BROWSE_SHOPS\":200,\"SHARE\":300}");
        task.setInflateMax(2000L);
        task.setInflateTimes(5);
        task.setInflateValidHours(24);
        couponTemplateMapper.updateById(task);
        String code = claimAndGetCode(alice, "{\"templateId\":" + task.getId() + ",\"requestId\":\"req-task\"}");

        mockMvc.perform(post("/api/v1/coupons/" + code + "/inflations").session(sessionOf(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"t1\",\"taskType\":\"BROWSE_SHOPS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.after").value(7.00));

        mockMvc.perform(post("/api/v1/coupons/" + code + "/inflations").session(sessionOf(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"t2\",\"taskType\":\"SHARE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.after").value(10.00));

        mockMvc.perform(post("/api/v1/coupons/" + code + "/inflations").session(sessionOf(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"t3\",\"taskType\":\"SHARE\"}"))
                .andExpect(status().isConflict());

        assertEquals(1000L, couponsOf(alice).get(0).getFaceValue());
    }

    // ---------------- CR-6 过期召回 ----------------

    @Test
    @DisplayName("新人券过期 8 天未下单：召回一次发回归红包，再跑不重复")
    void recall_grantsOnceToDormantNewcomer() throws Exception {
        CouponTemplate recallTpl = newActiveTemplate("回归红包", CouponType.NO_THRESHOLD, 2000, 0, 100, 1);
        ((CouponRecallServiceImpl) recallService).setRecallTemplateId(recallTpl.getId());
        Coupon newcomer = grantService.grantTo(alice.getId(), full30minus12.getId(), "REGISTER:" + alice.getId() + ":" + full30minus12.getId(), "REGISTER");
        newcomer.setValidTo(LocalDateTime.now().minusDays(8));
        couponMapper.updateById(newcomer);

        assertEquals(1, recallService.recallExpiredNewcomers());
        assertEquals(0, recallService.recallExpiredNewcomers(), "第二次跑不能重复发");

        List<Coupon> coupons = couponsOf(alice);
        assertEquals(2, coupons.size());
        assertTrue(coupons.stream().anyMatch(c -> ("RECALL:" + alice.getId()).equals(c.getRequestId())));
    }

    @Test
    @DisplayName("下过单的顾客即使新人券过期也不召回")
    void recall_skipsCustomerWithOrders() throws Exception {
        CouponTemplate recallTpl = newActiveTemplate("回归红包", CouponType.NO_THRESHOLD, 2000, 0, 100, 1);
        ((CouponRecallServiceImpl) recallService).setRecallTemplateId(recallTpl.getId());
        Coupon newcomer = grantService.grantTo(alice.getId(), full30minus12.getId(), "REGISTER:" + alice.getId() + ":" + full30minus12.getId(), "REGISTER");
        newcomer.setValidTo(LocalDateTime.now().minusDays(8));
        couponMapper.updateById(newcomer);
        addToCart(alice, dish1550, 3);
        mockMvc.perform(post("/api/v1/orders").session(sessionOf(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shopId\":" + shopA.getId() + ",\"addressId\":" + address.getId() + "}"))
                .andExpect(status().isCreated());

        assertEquals(0, recallService.recallExpiredNewcomers());
        assertEquals(1, couponsOf(alice).size());
    }

    // ---------------- 辅助 ----------------

    private String claimAndGetCode(User user, String body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/coupons/claims")
                        .session(sessionOf(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        // 按 UTF-8 读并用 Jackson 解析：用正则抠字段会被中文里的 0x85 字节（Java 正则视为换行）咬一口
        String json = result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return objectMapper.readTree(json).path("data").path("code").asText();
    }

    private void addToCart(User user, Dish dish, int quantity) throws Exception {
        mockMvc.perform(post("/api/v1/cart-items")
                        .session(sessionOf(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemType\":1,\"productId\":" + dish.getId() + ",\"quantity\":" + quantity + "}"))
                .andExpect(status().isCreated());
    }

    private String orderBody(String couponCode) {
        return "{\"shopId\":" + shopA.getId() + ",\"addressId\":" + address.getId()
                + ",\"couponCode\":\"" + couponCode + "\"}";
    }

    private List<Coupon> couponsOf(User user) {
        return couponMapper.selectList(new LambdaQueryWrapper<Coupon>().eq(Coupon::getUserId, user.getId()));
    }

    private List<CouponLog> logsOf(Coupon coupon) {
        return couponLogMapper.selectList(new LambdaQueryWrapper<CouponLog>()
                .eq(CouponLog::getCouponId, coupon.getId()).orderByAsc(CouponLog::getId));
    }
}
