package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import elm.common.exception.BusinessException;

import org.junit.jupiter.api.Test;

import java.util.List;

class AgentToolRegistryTest {
    @Test
    void acceptsNewToolWithoutChangingTheRegistry() {
        var extra = mock(AgentTool.class);
        when(extra.name()).thenReturn("today_special");
        assertSame(extra, new AgentToolRegistry(List.of(extra)).lookup("today_special"));
    }

    @Test
    void unknownToolCannotBeDispatched() {
        var registry = new AgentToolRegistry(List.of());
        assertThrows(BusinessException.class, () -> registry.lookup("place_order"));
    }
}
