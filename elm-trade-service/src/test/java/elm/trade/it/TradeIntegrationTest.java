package elm.trade.it;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.api.client.AccountClient;
import elm.api.client.CouponClient;
import elm.api.client.ShopClient;
import elm.api.dto.AddressSnapshotDTO;
import elm.api.dto.ItemPriceSnapshotDTO;
import elm.api.dto.ShopTradeSnapshotDTO;
import elm.common.ItemType;
import elm.common.UserRole;
import elm.common.auth.IdentityHeaders;
import elm.trade.entity.ShoppingCartItem;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.mapper.ShoppingCartItemMapper;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;

import javax.annotation.Resource;

/** 从 HTTP 请求走到交易数据库。店铺目录、账户和红包通过远程接口模拟。 */
@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:trade;MODE=MySQL;DB_CLOSE_DELAY=-1",
            "spring.datasource.username=sa",
            "spring.datasource.password=",
            "spring.datasource.driver-class-name=org.h2.Driver",
            "spring.cloud.nacos.discovery.enabled=false",
            "spring.cloud.discovery.enabled=false",
            "spring.cloud.service-registry.auto-registration.enabled=false",
            "elm.order-completed.publisher.enabled=false",
            "elm.order-async.mode=inline",
            "elm.order-async.consumer.enabled=false",
            "elm.order-async.stock.sweeper-enabled=false",
            "spring.autoconfigure.exclude=org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration",
            "seata.enabled=false",
            "spring.cloud.alibaba.seata.enabled=false"
        })
@AutoConfigureMockMvc
@Sql("/trade-test-schema.sql")
abstract class TradeIntegrationTest {

    protected static final long ALICE = 1L;
    protected static final long BOB = 2L;
    protected static final long SHOP_A = 11L;
    protected static final long SHOP_B = 12L;
    protected static final long DISH_A = 21L;
    protected static final long DISH_A2 = 22L;
    protected static final long DISH_B = 23L;
    protected static final long ADDRESS = 31L;

    @Resource protected MockMvc mvc;

    @Resource protected JdbcTemplate jdbc;

    @Resource protected ShoppingCartItemMapper carts;

    @Resource protected OrderMapper orders;

    @Resource protected OrderDetailMapper details;

    @MockBean protected ShopClient shops;

    @MockBean protected AccountClient accounts;

    @MockBean protected CouponClient coupons;

    @MockBean protected elm.api.client.WalletClient wallets;

    @MockBean protected elm.api.client.PointClient points;

    @MockBean protected elm.trade.service.StockReservation stockReservation;

    @MockBean protected elm.trade.service.OrderPendingStore pendingStore;

    protected ItemPriceSnapshotDTO dish;
    protected ShopTradeSnapshotDTO shop;

    /** 缓存集成测试只在检测到本地 Redis 时执行；可用 ORDER_CACHE_TEST_REDIS_PORT 覆盖默认端口。 */
    protected static boolean localRedisAvailable() {
        String configured = System.getProperty("ORDER_CACHE_TEST_REDIS_PORT");
        if (configured == null) {
            configured = System.getenv("ORDER_CACHE_TEST_REDIS_PORT");
        }
        int port = configured == null || configured.isBlank() ? 6379 : Integer.parseInt(configured);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 300);
            return true;
        } catch (IOException unavailable) {
            return false;
        }
    }

    @BeforeEach
    void prepare() {
        jdbc.update("DELETE FROM order_completed_outbox");
        jdbc.update("DELETE FROM order_refunds");
        jdbc.update("DELETE FROM order_details");
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM shopping_cart_items");
        when(stockReservation.reserve(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn("reservation-1");
        shop = new ShopTradeSnapshotDTO("A 店", BigDecimal.ZERO, BigDecimal.ZERO, null);
        when(shops.shop(SHOP_A)).thenReturn(shop);
        when(shops.shop(SHOP_B))
                .thenReturn(
                        new ShopTradeSnapshotDTO("B 店", BigDecimal.ZERO, BigDecimal.ZERO, null));
        dish = product(DISH_A, SHOP_A, "宫保鸡丁", "9.90");
        product(DISH_A2, SHOP_A, "麻婆豆腐", "12.00");
        product(DISH_B, SHOP_B, "鱼香肉丝", "15.50");
        when(accounts.address(ADDRESS))
                .thenReturn(new AddressSnapshotDTO("张三", "13800000001", "浙江", "文一西路 100 号"));
    }

    private ItemPriceSnapshotDTO product(long id, long shopId, String name, String price) {
        ItemPriceSnapshotDTO item =
                new ItemPriceSnapshotDTO(id, shopId, 41L, name, null, new BigDecimal(price), 10, 1);
        when(shops.item(ItemType.DISH, id)).thenReturn(item);
        return item;
    }

    protected RequestPostProcessor as(long userId) {
        return as(userId, UserRole.CUSTOMER);
    }

    protected RequestPostProcessor as(long userId, UserRole role) {
        return request -> {
            request.addHeader(IdentityHeaders.USER_ID, String.valueOf(userId));
            request.addHeader(IdentityHeaders.USER_ROLE, role.name());
            return request;
        };
    }

    protected void addDish(long userId, long dishId, int quantity) throws Exception {
        mvc.perform(
                        post("/api/v1/cart-items")
                                .with(as(userId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"productId\":"
                                                + dishId
                                                + ",\"quantity\":"
                                                + quantity
                                                + "}"))
                .andExpect(status().isCreated());
    }

    protected ResultActions order(long userId, long shopId) throws Exception {
        return mvc.perform(
                post("/api/v1/orders")
                        .with(as(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shopId\":" + shopId + ",\"addressId\":" + ADDRESS + "}"));
    }

    protected List<ShoppingCartItem> cartOf(long userId) {
        return carts.selectList(
                new LambdaQueryWrapper<ShoppingCartItem>().eq(ShoppingCartItem::getUserId, userId));
    }
}
