package elm.coupon.support;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 随机数来源。膨胀的随机增幅由服务端决定，测试时替换成固定值就能钉死结果。
 */
@FunctionalInterface
public interface RandomSource {

    /** 闭区间 [min, max] 内的随机 long */
    long nextBetween(long min, long max);

    RandomSource DEFAULT = (min, max) -> ThreadLocalRandom.current().nextLong(min, max + 1);
}
