package elm.point.service;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.point.mapper.PointLedgerMapper;
import elm.point.vo.PointBalanceVO;
import elm.point.vo.PointTransactionVO;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * 积分余额与积分流水的读缓存入口。
 *
 * <p>本轮只落方法签名，读路径一律回源；缓存键、版本来源与失效策略在实现轮补齐。
 */
@Slf4j
@Component
class PointQueryCache {

    private final PointLedgerMapper accounts;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;
    private final PointCacheMetrics metrics;

    PointQueryCache(PointLedgerMapper accounts, StringRedisTemplate redis, ObjectMapper json,
            @Value("${elm.point-cache.enabled:true}") boolean enabled,
            PointCacheMetrics metrics) {
        this.accounts = accounts;
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
        this.metrics = metrics;
    }

    PointBalanceVO readBalance(long userId, Supplier<PointBalanceVO> database) {
        return database.get();
    }

    PageResult<PointTransactionVO> readTransactions(long userId, PageQuery query,
            Supplier<PageResult<PointTransactionVO>> database) {
        return database.get();
    }
}
