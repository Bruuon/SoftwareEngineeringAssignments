package elm.common.event;

/**
 * 顾客注册成功事件。
 *
 * 放在 common 而不是 account：账号模块只负责"发生了什么"，谁关心由订阅方决定。
 * 红包模块靠它触发新人红包发放，账号模块因此不需要依赖红包模块。
 */
public class UserRegisteredEvent {

    private final Long userId;

    public UserRegisteredEvent(Long userId) {
        this.userId = userId;
    }

    public Long getUserId() {
        return userId;
    }
}
