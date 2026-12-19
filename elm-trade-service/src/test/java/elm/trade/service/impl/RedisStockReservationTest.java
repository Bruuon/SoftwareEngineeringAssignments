package elm.trade.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import elm.api.client.ShopClient;
import elm.api.dto.ItemPriceSnapshotDTO;
import elm.common.ItemType;
import elm.common.exception.BusinessException;
import elm.trade.entity.OrderDetail;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Redis 库存预扣的行为约定：先加载库存、Lua 原子扣减、凭证可回补。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Redis 库存预扣")
class RedisStockReservationTest {

    private static final long DISH = 21L;

    @Mock private StringRedisTemplate redis;
    @Mock private ShopClient shopClient;
    @Mock private ValueOperations<String, String> value;
    @Mock private HashOperations<String, Object, Object> hash;
    @Mock private ZSetOperations<String, String> zset;

    private RedisStockReservation reservation;

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(value);
        when(redis.opsForHash()).thenReturn(hash);
        when(redis.opsForZSet()).thenReturn(zset);
        reservation = new RedisStockReservation(redis, shopClient, 300);
    }

    @Test
    @DisplayName("库存充足时扣减并返回预扣凭证")
    void reserve_whenStockEnough_returnsReservation() {
        when(value.get("trade:stock:v1:dish:21")).thenReturn("10");
        when(redis.execute(any(RedisScript.class), anyList(), anyString())).thenReturn(1L);

        String id = reservation.reserve("ORD-1", 60L, List.of(dishLine(3)));

        assertNotNull(id);
        verify(redis).execute(any(RedisScript.class), eq(List.of("trade:stock:v1:dish:21")), eq("3"));
        verify(hash).putAll(eq("trade:stock:v1:reservation:" + id), any(Map.class));
        verify(zset).add(eq("trade:stock:v1:reservations"), eq(id), any(Double.class));
        org.mockito.ArgumentCaptor<java.time.Duration> ttlCaptor =
                org.mockito.ArgumentCaptor.forClass(java.time.Duration.class);
        verify(redis).expire(eq("trade:stock:v1:reservation:" + id), ttlCaptor.capture());
        assertTrue(
                ttlCaptor.getValue().getSeconds() > 300,
                "预扣哈希键的 TTL 必须严格大于超时扫描阈值，避免扫描回补时哈希已被 Redis 过期删除");
    }

    @Test
    @DisplayName("库存不足时抛业务异常，不写预扣凭证")
    void reserve_whenStockNotEnough_throws() {
        when(value.get("trade:stock:v1:dish:21")).thenReturn("1");
        when(redis.execute(any(RedisScript.class), anyList(), anyString())).thenReturn(0L);

        BusinessException ex =
                assertThrows(
                        BusinessException.class,
                        () -> reservation.reserve("ORD-1", 60L, List.of(dishLine(3))));

        assertTrue(ex.getMessage().contains("库存"));
        verify(hash, never()).putAll(anyString(), any(Map.class));
    }

    @Test
    @DisplayName("Redis 中没有库存键时从商品服务加载后重试")
    void reserve_whenStockKeyMissing_loadsFromCatalog() {
        when(value.get("trade:stock:v1:dish:21")).thenReturn(null, "10");
        when(value.setIfAbsent(eq("trade:stock:v1:dish:21"), anyString(), any(java.time.Duration.class)))
                .thenReturn(true);
        when(shopClient.item(ItemType.DISH, DISH))
                .thenReturn(new ItemPriceSnapshotDTO(
                        DISH, 11L, 41L, "宫保鸡丁", null, new BigDecimal("9.90"), 10, 1));
        when(redis.execute(any(RedisScript.class), anyList(), anyString())).thenReturn(1L);

        String id = reservation.reserve("ORD-1", 60L, List.of(dishLine(3)));

        assertNotNull(id);
        verify(shopClient).item(ItemType.DISH, DISH);
    }

    @Test
    @DisplayName("回补预扣库存并删除凭证")
    void release_restoresStockAndRemovesReservation() {
        when(hash.entries("trade:stock:v1:reservation:r1"))
                .thenReturn(Map.of("21", "3", "orderNo", "ORD-1", "orderId", "60"));
        when(redis.execute(any(RedisScript.class), anyList(), anyString())).thenReturn(1L);

        reservation.release("r1");

        verify(redis).execute(any(RedisScript.class), eq(List.of("trade:stock:v1:dish:21")), eq("3"));
        verify(redis).delete(List.of("trade:stock:v1:reservation:r1"));
        verify(zset).remove("trade:stock:v1:reservations", "r1");
    }

    @Test
    @DisplayName("确认预扣只清理凭证，不把库存加回去")
    void confirm_onlyRemovesReservation() {
        reservation.confirm("r1");

        verify(redis).delete(List.of("trade:stock:v1:reservation:r1"));
        verify(zset).remove("trade:stock:v1:reservations", "r1");
        verify(redis, never()).execute(any(RedisScript.class), anyList(), anyString());
    }

    @Test
    @DisplayName("超时凭证按到期时间从有序集合读取")
    void expiredReservationIds_readsDueEntries() {
        when(zset.rangeByScore(eq("trade:stock:v1:reservations"), eq(0D), any(Double.class)))
                .thenReturn(new java.util.LinkedHashSet<>(List.of("r1", "r2")));

        List<String> ids = reservation.expiredReservationIds();

        assertEquals(List.of("r1", "r2"), ids);
    }

    @Test
    @DisplayName("凭证上能取回订单号与订单 id，供超时任务判断订单是否已落库")
    void reservationKeepsOrderIdentity() {
        when(hash.get("trade:stock:v1:reservation:r1", "orderNo")).thenReturn("ORD-1");
        when(hash.get("trade:stock:v1:reservation:r1", "orderId")).thenReturn("60");

        assertEquals("ORD-1", reservation.orderNoOf("r1"));
        assertEquals(60L, reservation.orderIdOf("r1"));
    }

    @Test
    @DisplayName("已落库订单取消时按明细回补，不存在的库存键保持不创建")
    void restore_skipsMissingKeys() {
        when(redis.execute(any(RedisScript.class), anyList(), anyString())).thenReturn(0L);

        reservation.restore(List.of(dishLine(2)));

        verify(redis).execute(any(RedisScript.class), eq(List.of("trade:stock:v1:dish:21")), eq("2"));
    }

    private static OrderDetail dishLine(int quantity) {
        OrderDetail detail = new OrderDetail();
        detail.setItemType(ItemType.DISH);
        detail.setDishId(DISH);
        detail.setQuantity(quantity);
        return detail;
    }
}
