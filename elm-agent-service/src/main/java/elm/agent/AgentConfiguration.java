package elm.agent;

import elm.api.client.*;
import elm.api.config.FeignConfiguration;
import elm.common.GlobalExceptionHandler;
import elm.common.auth.IdentityFilter;

import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.*;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

@Configuration
@EnableFeignClients(
        clients = {AgentMenuClient.class, AgentCouponsClient.class, AgentCartClient.class})
@Import({FeignConfiguration.class, IdentityFilter.class, GlobalExceptionHandler.class})
public class AgentConfiguration {
    @Bean
    AgentMetrics agentMetrics(MeterRegistry registry) {
        return new AgentMetrics(registry);
    }

    @Bean
    LlmChatPort model(
            @Value("${elm.agent.dashscope.api-key}") String key,
            @Value("${elm.agent.dashscope.timeout-seconds}") int seconds,
            AgentMetrics metrics) {
        Duration timeout = Duration.ofSeconds(seconds);
        return new DashScopeOpenAiClient(
                HttpClient.newBuilder().connectTimeout(timeout).build(),
                URI.create("https://dashscope.aliyuncs.com/compatible-mode/v1"),
                key,
                timeout,
                metrics);
    }

    @Bean
    EmbeddingPort embeddingPort(
            @Value("${elm.agent.dashscope.api-key}") String key,
            @Value("${elm.agent.dashscope.embedding-model:text-embedding-v4}") String embeddingModel,
            @Value("${elm.agent.dashscope.embedding-dimensions:1024}") int dimensions,
            @Value("${elm.agent.dashscope.timeout-seconds}") int seconds,
            AgentMetrics metrics) {
        Duration timeout = Duration.ofSeconds(seconds);
        return new DashScopeEmbeddingClient(
                HttpClient.newBuilder().connectTimeout(timeout).build(),
                URI.create("https://dashscope.aliyuncs.com/compatible-mode/v1"),
                key,
                embeddingModel,
                dimensions,
                timeout,
                metrics);
    }

    @Bean
    RerankPort rerankPort(
            @Value("${elm.agent.dashscope.api-key}") String key,
            @Value("${elm.agent.dashscope.rerank-model:qwen3-rerank}") String rerankModel,
            @Value(
                            "${elm.agent.dashscope.rerank-url:https://dashscope.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank}")
                    String rerankUrl,
            @Value("${elm.agent.dashscope.timeout-seconds}") int seconds,
            AgentMetrics metrics) {
        Duration timeout = Duration.ofSeconds(seconds);
        return new DashScopeRerankClient(
                HttpClient.newBuilder().connectTimeout(timeout).build(),
                URI.create(rerankUrl),
                key,
                rerankModel,
                timeout,
                metrics);
    }

    @Bean
    ConversationStore conversations(
            StringRedisTemplate redis,
            @Value("${elm.agent.max-history-messages}") int maxMessages) {
        return new ConversationStore(redis, 1000, maxMessages);
    }

    @Bean
    AgentServiceImpl agent(
            LlmChatPort model,
            List<AgentTool> tools,
            ConversationStore store,
            @Value("${elm.agent.max-tool-steps}") int steps,
            AgentMetrics metrics) {
        return new AgentServiceImpl(model, tools, store, steps, metrics);
    }
}
