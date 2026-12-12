package elm.alert.notify;

import elm.alert.entity.AlertEvent;

/**
 * 通知抑制链的一环（责任链）：每个环节只回答"我要不要拦下这条告警"。
 *
 * <p>顺序由实现类上的 {@code @Order} 决定，由 {@link SuppressionChain} 统一编排，
 * 环节之间互不引用，新增一环不需要改已有环节。
 */
public abstract class AbstractSuppressionLink {

    public boolean suppressed(AlertEvent event) {
        return blocked(event);
    }

    protected abstract boolean blocked(AlertEvent event);
}
