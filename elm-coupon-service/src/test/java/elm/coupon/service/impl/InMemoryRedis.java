package elm.coupon.service.impl;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/**
 * 测试用的内存 Redis：只实现读缓存用到的 get / setIfAbsent / set 和“比较后删除”脚本。
 *
 * <p>并发用例要在真实线程上验证“只有一个请求回源”，用内存实现让等待可见，又不依赖本地 Redis 或 sleep。
 * 脚本按 {@code loading:} 前缀识别占位票：只有键上仍是自己那张票时才删，等价于生产里的比较删除。
 */
final class InMemoryRedis {

    /** 键值内容；占位票与正式值写在同一个键上，和生产的占位票模式一致。 */
    final Map<String, String> entries = new ConcurrentHashMap<>();

    /** 有请求读到占位票时放行：用例据此确认“第二个请求已经进入等待”，不靠 sleep 卡时间。 */
    final CountDownLatch loadingObserved = new CountDownLatch(1);

    final StringRedisTemplate template = mock(StringRedisTemplate.class);

    @SuppressWarnings("unchecked")
    InMemoryRedis() {
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenAnswer(call -> {
            String value = entries.get(call.getArgument(0, String.class));
            if (value != null && value.startsWith("loading:")) {
                loadingObserved.countDown();
            }
            return value;
        });
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenAnswer(call -> entries.putIfAbsent(
                        call.getArgument(0, String.class), call.getArgument(1, String.class)) == null);
        doAnswer(call -> {
            entries.put(call.getArgument(0, String.class), call.getArgument(1, String.class));
            return null;
        }).when(values).set(anyString(), anyString(), any(Duration.class));
        when(template.execute(any(), anyList(), any())).thenAnswer(call -> {
            List<String> keys = call.getArgument(1, List.class);
            Object argument = call.getArgument(2);
            Object ticket = argument instanceof Object[] varargs ? varargs[0] : argument;
            String key = keys.get(0);
            if (ticket != null && ticket.equals(entries.get(key))) {
                entries.remove(key);
                return 1L;
            }
            return 0L;
        });
    }

    /** 当前是否还有未被清除的占位票。 */
    boolean holdsLoadingTicket() {
        return entries.values().stream().anyMatch(value -> value.startsWith("loading:"));
    }
}
