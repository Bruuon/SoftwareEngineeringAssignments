package elm.alert.engine;

import lombok.RequiredArgsConstructor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 周期性触发评估，管理端也可以手动触发同一个入口。 */
@Component
@RequiredArgsConstructor
public class AlertEvaluationJob {
    private static final Logger LOG = LoggerFactory.getLogger(AlertEvaluationJob.class);

    private final AlertEngine engine;

    @Scheduled(fixedDelayString = "${elm.alert.evaluate-interval-ms:10000}")
    public void evaluate() {
        int raised = engine.evaluate();
        if (raised > 0) {
            LOG.info("本轮评估产生 {} 条接口告警", raised);
        }
    }
}
