package elm.alert.collect;

import elm.common.metrics.MetricSnapshot;

import org.springframework.stereotype.Component;

/** 保存最近一次从网关取到的快照，评估器只读内存，不去实时拖网关。 */
@Component
public class MetricSnapshotStore {
    private volatile MetricSnapshot snapshot = MetricSnapshot.empty();

    public void replace(MetricSnapshot snapshot) {
        this.snapshot = snapshot == null ? MetricSnapshot.empty() : snapshot;
    }

    public MetricSnapshot snapshot() {
        return snapshot;
    }
}
