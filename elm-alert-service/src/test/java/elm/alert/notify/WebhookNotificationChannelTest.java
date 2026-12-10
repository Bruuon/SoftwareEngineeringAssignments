package elm.alert.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import elm.alert.entity.AlertEvent;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.hamcrest.Matchers.containsString;

class WebhookNotificationChannelTest {
    private final RestTemplate template = new RestTemplate();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
    private final WebhookNotificationChannel channel =
            new WebhookNotificationChannel(template, "https://hook.example/alert", 3000);

    @Test
    void configuredOnlyWhenWebhookUrlPresent() {
        assertThat(channel.configured()).isTrue();
        assertThat(channel.name()).isEqualTo("WEBHOOK");
        assertThat(new WebhookNotificationChannel(template, "  ", 3000).configured()).isFalse();
    }

    @Test
    void postsTextMessageWithSeverityPrefix() {
        server.expect(requestTo("https://hook.example/alert"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.msg_type").value("text"))
                .andExpect(jsonPath("$.content.text").value(containsString("严重")))
                .andExpect(jsonPath("$.content.text").value(containsString("错误率")))
                .andRespond(withSuccess());

        channel.send(event());

        server.verify();
    }

    @Test
    void skipsSendingWhenWebhookIsNotConfigured() {
        new WebhookNotificationChannel(template, "", 3000).send(event());

        server.verify();
    }

    @Test
    void wrapsTransportFailureIntoIllegalState() {
        server.expect(requestTo("https://hook.example/alert"))
                .andRespond(withServerError());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> channel.send(event()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Webhook");
    }

    private static AlertEvent event() {
        AlertEvent event = new AlertEvent();
        event.setId(1L);
        event.setRuleId(7L);
        event.setRuleName("下单接口错误率");
        event.setEndpoint("GET /api/v1/orders/{id}");
        event.setSeverity("CRITICAL");
        event.setObservedValue(12.5);
        event.setThreshold(5.0);
        event.setMessage("GET /api/v1/orders/{id} 最近 60 秒错误率为 12.50%，达到告警阈值 5.00%");
        event.setChannels("WEBHOOK");
        return event;
    }
}
