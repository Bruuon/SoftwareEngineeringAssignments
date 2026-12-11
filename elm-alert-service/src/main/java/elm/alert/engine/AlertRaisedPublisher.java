package elm.alert.engine;

import elm.alert.entity.AlertEvent;
import elm.alert.entity.AlertRule;
import elm.alert.evaluate.AlertFinding;
import elm.alert.service.AlertEventService;

import lombok.RequiredArgsConstructor;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** 把一次命中转成告警事件并广播出去，冷却期内的重复命中在这里被吞掉。 */
@Component
@RequiredArgsConstructor
public class AlertRaisedPublisher {
    private final AlertCooldownTracker cooldown;
    private final ApplicationEventPublisher publisher;
    private final AlertEventService events;

    /** @return 本次是否真的产生了新告警 */
    public boolean publish(AlertFinding finding) {
        AlertRule rule = finding.rule();
        int silenceSeconds = rule.getSilenceSeconds() == null ? 0 : rule.getSilenceSeconds();
        if (!cooldown.allow(rule.getId(), finding.endpoint(), silenceSeconds)) {
            return false;
        }
        AlertEvent event = events.build(finding);
        publisher.publishEvent(event);
        return true;
    }
}
