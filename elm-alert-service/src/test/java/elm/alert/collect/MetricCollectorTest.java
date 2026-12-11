package elm.alert.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import elm.common.metrics.MetricBucket;
import elm.common.metrics.MetricSnapshot;

import org.junit.jupiter.api.Test;

import java.util.List;

class MetricCollectorTest {
    private final GatewayMetricsClient client = mock(GatewayMetricsClient.class);
    private final MetricSnapshotStore store = new MetricSnapshotStore();
    private final MetricCollector collector = new MetricCollector(client, store);

    @Test
    void replacesStoredSnapshotWithLatestFetch() {
        assertThat(store.snapshot().isEmpty()).isTrue();
        MetricSnapshot snapshot =
                new MetricSnapshot(100, 10, List.of(new MetricBucket(90, List.of())));
        when(client.fetch()).thenReturn(snapshot);

        collector.collect();

        assertThat(store.snapshot()).isSameAs(snapshot);
    }
}
