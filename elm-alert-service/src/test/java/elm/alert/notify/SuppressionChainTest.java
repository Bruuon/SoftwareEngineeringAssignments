package elm.alert.notify;

import static org.assertj.core.api.Assertions.assertThat;

import elm.alert.entity.AlertEvent;

import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.Order;

import java.util.ArrayList;
import java.util.List;

/** 抑制链的编排：顺序由 {@link Order} 决定，与注入顺序无关；任一环拦下即终止。 */
class SuppressionChainTest {
    private final List<String> visited = new ArrayList<>();

    @Test
    void runsLinksByOrderAnnotationRegardlessOfInjectionOrder() {
        SuppressionChain chain = new SuppressionChain(List.of(new Second(visited), new First(visited)));

        assertThat(chain.suppressed(event())).isFalse();
        assertThat(visited).containsExactly("first", "second");
    }

    @Test
    void stopsAtTheFirstBlockingLink() {
        SuppressionChain chain = new SuppressionChain(List.of(new Second(visited), new Blocking(visited)));

        assertThat(chain.suppressed(event())).isTrue();
        assertThat(visited).containsExactly("blocking");
    }

    @Test
    void emptyChainNeverSuppresses() {
        assertThat(new SuppressionChain(List.of()).suppressed(event())).isFalse();
    }

    private static AlertEvent event() {
        AlertEvent event = new AlertEvent();
        event.setId(1L);
        event.setChannels("LOG");
        return event;
    }

    @Order(10)
    static class First extends AbstractSuppressionLink {
        private final List<String> visited;

        First(List<String> visited) {
            this.visited = visited;
        }

        @Override
        protected boolean blocked(AlertEvent event) {
            visited.add("first");
            return false;
        }
    }

    @Order(20)
    static class Second extends AbstractSuppressionLink {
        private final List<String> visited;

        Second(List<String> visited) {
            this.visited = visited;
        }

        @Override
        protected boolean blocked(AlertEvent event) {
            visited.add("second");
            return false;
        }
    }

    @Order(5)
    static class Blocking extends AbstractSuppressionLink {
        private final List<String> visited;

        Blocking(List<String> visited) {
            this.visited = visited;
        }

        @Override
        protected boolean blocked(AlertEvent event) {
            visited.add("blocking");
            return true;
        }
    }
}
