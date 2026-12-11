package elm.alert.collect;

import elm.common.metrics.MetricSnapshot;

import lombok.RequiredArgsConstructor;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定时把网关指标搬进本地快照，采集失败时保留上一份数据。 */
@Component
@RequiredArgsConstructor
public class MetricCollector {
    private final GatewayMetricsClient client;
    private final MetricSnapshotStore store;

    @Scheduled(fixedDelayString = "${elm.alert.collect-interval-ms:10000}")
    public void collect() {
        MetricSnapshot snapshot = client.fetch();
        if (snapshot.isEmpty()) {
            return;
        }
        store.replace(snapshot);
    }
}
