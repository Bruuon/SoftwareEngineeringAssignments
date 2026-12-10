package elm.alert.collect;

import elm.common.metrics.MetricSnapshot;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/** 从网关的内部接口拉取指标快照。 */
@Component
public class GatewayMetricsClient {
    private static final Logger LOG = LoggerFactory.getLogger(GatewayMetricsClient.class);
    private static final String SNAPSHOT_PATH = "/internal/api-metrics";

    private final RestTemplate restTemplate;
    private final String gatewayUrl;

    /** 有两个构造器，必须显式告诉容器用哪一个，否则启动时报"没有默认构造器"。 */
    @Autowired
    public GatewayMetricsClient(
            RestTemplateBuilder builder,
            @Value("${elm.alert.gateway-url:http://localhost:8080}") String gatewayUrl) {
        this(
                builder.setConnectTimeout(Duration.ofSeconds(1))
                        .setReadTimeout(Duration.ofSeconds(2))
                        .build(),
                gatewayUrl);
    }

    GatewayMetricsClient(RestTemplate restTemplate, String gatewayUrl) {
        this.restTemplate = restTemplate;
        this.gatewayUrl = gatewayUrl;
    }

    /**
     * 网关不可用时返回空快照而不是抛异常：告警服务不能因为观测对象挂了就停摆，
     * 上一份快照由调用方决定是否保留。
     */
    public MetricSnapshot fetch() {
        try {
            MetricSnapshot snapshot =
                    restTemplate.getForObject(gatewayUrl + SNAPSHOT_PATH, MetricSnapshot.class);
            return snapshot == null ? MetricSnapshot.empty() : snapshot;
        } catch (RestClientException unavailable) {
            LOG.warn("拉取网关指标失败：{}", unavailable.getMessage());
            return MetricSnapshot.empty();
        }
    }
}
