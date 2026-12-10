package elm.alert.notify;

import elm.alert.entity.AlertEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

/**
 * 免打扰时段：配置 23:00-07:00 时，这段时间只落库不推送。
 *
 * <p>区间可以跨零点；配置写错时按"不抑制"处理—— 宁可多推一条，也不要因为笔误静默掉所有告警。
 */
@Component
@Order(10)
public class QuietHoursLink extends AbstractSuppressionLink {
    private static final Logger LOG = LoggerFactory.getLogger(QuietHoursLink.class);

    private final Clock clock;
    private final String quietHours;

    public QuietHoursLink(Clock clock, @Value("${elm.alert.quiet-hours:}") String quietHours) {
        this.clock = clock;
        this.quietHours = quietHours;
    }

    @Override
    protected boolean blocked(AlertEvent event) {
        if (quietHours == null || quietHours.isBlank()) {
            return false;
        }
        String[] bounds = quietHours.split("-");
        if (bounds.length != 2) {
            LOG.warn("免打扰时段配置格式不正确：{}", quietHours);
            return false;
        }
        try {
            LocalTime start = LocalTime.parse(bounds[0].trim());
            LocalTime end = LocalTime.parse(bounds[1].trim());
            if (start.equals(end)) {
                return false;
            }
            LocalTime now = LocalTime.now(clock);
            return start.isBefore(end)
                    ? !now.isBefore(start) && now.isBefore(end)
                    : !now.isBefore(start) || now.isBefore(end);
        } catch (DateTimeParseException invalid) {
            LOG.warn("免打扰时段配置格式不正确：{}", quietHours);
            return false;
        }
    }
}
