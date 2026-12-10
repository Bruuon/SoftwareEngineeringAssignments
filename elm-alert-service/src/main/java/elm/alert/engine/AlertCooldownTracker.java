package elm.alert.engine;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** 告警静默：同一规则对同一接口，在 silenceSeconds 内只提醒一次。 */
@Component
@RequiredArgsConstructor
public class AlertCooldownTracker {
    private static final int MAX_TRACKED = 10_000;
    private static final long RETENTION_SECONDS = 3600;

    private final Clock clock;
    private final Map<String, Instant> raisedAt = new ConcurrentHashMap<>();

    public boolean allow(long ruleId, String endpoint, int silenceSeconds) {
        if (silenceSeconds <= 0) {
            return true;
        }
        Instant now = clock.instant();
        AtomicBoolean allowed = new AtomicBoolean(false);
        raisedAt.compute(
                ruleId + "|" + endpoint,
                (key, last) -> {
                    if (last != null && Duration.between(last, now).getSeconds() < silenceSeconds) {
                        return last;
                    }
                    allowed.set(true);
                    return now;
                });
        if (raisedAt.size() > MAX_TRACKED) {
            raisedAt.entrySet()
                    .removeIf(
                            entry ->
                                    Duration.between(entry.getValue(), now).getSeconds()
                                            > RETENTION_SECONDS);
        }
        return allowed.get();
    }
}
