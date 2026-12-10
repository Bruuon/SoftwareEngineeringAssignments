package elm.alert.notify;

import elm.alert.entity.AlertEvent;

/**
 * 通知渠道（策略）：一种投递方式一个实现，规则里的 channels 存的就是这里的 name。
 */
public interface AlertNotificationChannel {

    String name();

    /** 是否已配置好可用的凭据或地址；未配置时静默跳过，不视为失败。 */
    boolean configured();

    void send(AlertEvent event);
}
