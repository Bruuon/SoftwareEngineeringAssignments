package elm.coupon.constant;

/**
 * 膨胀模式（CR-4）。随机：区间内随机增幅；任务：完成指定任务获得固定增幅。
 * 运营在模板上二选一，两种模式共用上限、次数、有效期收紧这些规则。
 */
public final class InflateMode {

    public static final int RANDOM = 1;
    public static final int TASK = 2;

    private InflateMode() {
    }
}
