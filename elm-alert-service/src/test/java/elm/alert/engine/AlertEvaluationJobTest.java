package elm.alert.engine;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

/** 调度入口：只是把定时触发接到引擎上，管理端手动评估也走同一个方法。 */
class AlertEvaluationJobTest {
    private final AlertEngine engine = mock(AlertEngine.class);
    private final AlertEvaluationJob job = new AlertEvaluationJob(engine);

    @Test
    void delegatesToEngineEvenWhenNothingRaised() {
        when(engine.evaluate()).thenReturn(0);

        job.evaluate();

        verify(engine).evaluate();
    }

    @Test
    void toleratesRoundsThatProduceEvents() {
        when(engine.evaluate()).thenReturn(3);

        job.evaluate();

        verify(engine).evaluate();
    }
}
