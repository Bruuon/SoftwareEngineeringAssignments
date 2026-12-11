package elm.alert.notify;

import elm.alert.entity.AlertEvent;

import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 抑制链（责任链）：把容器里所有抑制环节按 {@code @Order} 串起来，任一环拦下即终止。
 *
 * <p>链的成员与顺序完全由 Bean 与注解决定，调整顺序或新增环节都不需要改本类与调用方。
 */
@Component
public class SuppressionChain {
    private final List<AbstractSuppressionLink> links;

    public SuppressionChain(List<AbstractSuppressionLink> links) {
        List<AbstractSuppressionLink> ordered = new ArrayList<>(links);
        AnnotationAwareOrderComparator.sort(ordered);
        this.links = List.copyOf(ordered);
    }

    public boolean suppressed(AlertEvent event) {
        for (AbstractSuppressionLink link : links) {
            if (link.suppressed(event)) {
                return true;
            }
        }
        return false;
    }
}
