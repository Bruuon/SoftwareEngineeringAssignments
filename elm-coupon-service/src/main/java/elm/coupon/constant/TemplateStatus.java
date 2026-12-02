package elm.coupon.constant;

/**
 * 模板状态：草稿 → 生效中 ⇄ 已暂停 → 已结束。
 * 「已暂停」就是运营的一键止血：停止发放，已发出的券不受影响。
 */
public final class TemplateStatus {

    public static final int DRAFT = 0;
    public static final int ACTIVE = 1;
    public static final int PAUSED = 2;
    public static final int ENDED = 3;

    private TemplateStatus() {
    }
}
