package elm.alert.notify;

import elm.alert.domain.AlertSeverity;
import elm.alert.entity.AlertEvent;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.Map;

/** Webhook 渠道：按飞书群机器人的文本消息格式投递，未配置地址时视为不可用。 */
@Component
public class WebhookNotificationChannel implements AlertNotificationChannel {
    public static final String NAME = "WEBHOOK";

    private final RestTemplate restTemplate;
    private final String webhookUrl;

    /** 有两个构造器，必须显式告诉容器用哪一个，否则启动时报"没有默认构造器"。 */
    @Autowired
    public WebhookNotificationChannel(
            RestTemplateBuilder builder,
            @Value("${elm.alert.webhook-url:}") String webhookUrl,
            @Value("${elm.alert.webhook-timeout-ms:3000}") int timeoutMs) {
        this(
                builder.setConnectTimeout(Duration.ofMillis(timeoutMs))
                        .setReadTimeout(Duration.ofMillis(timeoutMs))
                        .build(),
                webhookUrl,
                timeoutMs);
    }

    WebhookNotificationChannel(RestTemplate restTemplate, String webhookUrl, int timeoutMs) {
        this.restTemplate = restTemplate;
        this.webhookUrl = webhookUrl;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean configured() {
        return webhookUrl != null && !webhookUrl.isBlank();
    }

    @Override
    public void send(AlertEvent event) {
        if (!configured()) {
            return;
        }
        Map<String, Object> payload =
                Map.of("msg_type", "text", "content", Map.of("text", text(event)));
        try {
            restTemplate.postForEntity(webhookUrl, payload, String.class);
        } catch (RestClientException failure) {
            throw new IllegalStateException("Webhook 通知发送失败：" + failure.getMessage(), failure);
        }
    }

    private static String text(AlertEvent event) {
        String severity = AlertSeverity.parse(event.getSeverity()).displayName();
        return "【" + severity + "】" + event.getMessage();
    }
}
