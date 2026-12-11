package elm.alert.domain;

import elm.common.exception.ParamException;

/** 告警严重级别，决定管理端标色与通知文案前缀。 */
public enum AlertSeverity {
    WARNING("警告"),
    CRITICAL("严重");

    private final String displayName;

    AlertSeverity(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public static AlertSeverity parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return WARNING;
        }
        try {
            return AlertSeverity.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException unsupported) {
            throw new ParamException("不支持的告警级别：" + raw);
        }
    }
}
