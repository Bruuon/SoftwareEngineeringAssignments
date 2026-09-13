package elm.coupon.support;

import elm.common.exception.ParamException;

import java.math.BigDecimal;

/**
 * 元 ⇄ 分 转换。红包模块内部一律用「分」做整数运算，只在 DTO/VO 边界经过这里。
 * 精度超过分的金额直接拒绝，不做四舍五入——舍入方向就是资损方向。
 */
public final class Money {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private Money() {
    }

    /** 元转分。null 视为 0；小数位超过 2 位抛 ParamException */
    public static long toCents(BigDecimal yuan) {
        if (yuan == null) {
            return 0L;
        }
        BigDecimal stripped = yuan.stripTrailingZeros();
        if (stripped.scale() > 2) {
            throw new ParamException("金额精度不能超过分：" + yuan.toPlainString());
        }
        return yuan.multiply(HUNDRED).longValueExact();
    }

    /** 分转元，固定两位小数 */
    public static BigDecimal toYuan(long cents) {
        return BigDecimal.valueOf(cents, 2);
    }
}
