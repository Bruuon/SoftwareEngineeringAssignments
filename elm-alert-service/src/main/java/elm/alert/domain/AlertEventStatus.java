package elm.alert.domain;

/** 告警事件的处理状态：新产生为 OPEN，管理员确认后为 ACKED。 */
public enum AlertEventStatus {
    OPEN,
    ACKED
}
