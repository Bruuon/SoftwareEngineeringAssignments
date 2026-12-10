package elm.alert.evaluate;

import elm.alert.entity.AlertRule;

/**
 * 一次命中的告警。
 *
 * @param rule 命中的规则
 * @param endpoint "GET /api/v1/orders/{id}" 形式的接口标识
 * @param observedValue 触发时的观测值
 * @param message 可直接展示与推送的告警文案
 */
public record AlertFinding(
        AlertRule rule, String endpoint, double observedValue, String message) {}
