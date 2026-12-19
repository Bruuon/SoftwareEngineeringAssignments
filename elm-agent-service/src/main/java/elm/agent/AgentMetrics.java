package elm.agent;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import java.time.Duration;

/**
 * 导购助手的运行指标。
 *
 * <p>标签只用模型名、工具名和结果这类取值有限的维度，不按用户或会话打标签，避免时间序列数量随用户增长。
 */
public class AgentMetrics {
    public static final String SUCCESS = "success";
    public static final String ERROR = "error";

    private final MeterRegistry registry;

    public AgentMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /** 单元测试和未接入监控的场景使用，指标只保存在内存里。 */
    public static AgentMetrics standalone() {
        return new AgentMetrics(new SimpleMeterRegistry());
    }

    /** 一次完整回复：从收到问题到给出答案或失败。outcome 为 answered 或 failed。 */
    public void recordReply(String outcome, Duration duration) {
        Timer.builder("elm.agent.replies")
                .description("导购助手完整回复耗时")
                .tag("outcome", outcome)
                .publishPercentileHistogram()
                .minimumExpectedValue(Duration.ofMillis(100))
                .maximumExpectedValue(Duration.ofMinutes(2))
                .register(registry)
                .record(duration);
    }

    /** 一次成功回复中调用工具的次数。 */
    public void recordToolSteps(int steps) {
        DistributionSummary.builder("elm.agent.reply.tool.steps")
                .description("每次回复调用工具的次数")
                .register(registry)
                .record(steps);
    }

    public void recordLlmCall(String model, String outcome, Duration duration) {
        Timer.builder("elm.agent.llm.calls")
                .description("调用大模型的耗时")
                .tag("model", model)
                .tag("outcome", outcome)
                .publishPercentileHistogram()
                .minimumExpectedValue(Duration.ofMillis(100))
                .maximumExpectedValue(Duration.ofMinutes(1))
                .register(registry)
                .record(duration);
    }

    public void recordTokens(String model, long promptTokens, long completionTokens) {
        tokens(model, "prompt").increment(promptTokens);
        tokens(model, "completion").increment(completionTokens);
    }

    public void recordEmbeddingCall(String model, String outcome, Duration duration) {
        Timer.builder("elm.agent.embedding.calls")
                .description("调用文本向量模型的耗时")
                .tag("model", model)
                .tag("outcome", outcome)
                .publishPercentileHistogram()
                .minimumExpectedValue(Duration.ofMillis(10))
                .maximumExpectedValue(Duration.ofSeconds(30))
                .register(registry)
                .record(duration);
    }

    public void recordRerankCall(String model, String outcome, Duration duration) {
        Timer.builder("elm.agent.rerank.calls")
                .description("调用文本重排序模型的耗时")
                .tag("model", model)
                .tag("outcome", outcome)
                .publishPercentileHistogram()
                .minimumExpectedValue(Duration.ofMillis(10))
                .maximumExpectedValue(Duration.ofSeconds(30))
                .register(registry)
                .record(duration);
    }

    public void recordToolCall(String tool, String outcome, Duration duration) {
        Timer.builder("elm.agent.tool.calls")
                .description("导购工具的调用耗时")
                .tag("tool", tool)
                .tag("outcome", outcome)
                .publishPercentileHistogram()
                .minimumExpectedValue(Duration.ofMillis(1))
                .maximumExpectedValue(Duration.ofSeconds(10))
                .register(registry)
                .record(duration);
    }

    /** 检索类工具每次返回的证据条数；返回 0 条时另计一次空检索。 */
    public void recordRetrieval(String tool, int contexts) {
        DistributionSummary.builder("elm.agent.tool.retrieved.contexts")
                .description("检索类工具每次返回的证据条数")
                .tag("tool", tool)
                .register(registry)
                .record(contexts);
        if (contexts == 0) {
            Counter.builder("elm.agent.tool.empty.retrievals")
                    .description("检索类工具没有返回任何证据的次数")
                    .tag("tool", tool)
                    .register(registry)
                    .increment();
        }
    }

    private Counter tokens(String model, String type) {
        return Counter.builder("elm.agent.llm.tokens")
                .description("大模型消耗的 token 数")
                .tag("model", model)
                .tag("type", type)
                .register(registry);
    }
}
