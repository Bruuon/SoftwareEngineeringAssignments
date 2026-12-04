package elm.agent;

import elm.common.exception.BusinessException;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public class AgentToolRegistry {
    private final Map<String, AgentTool> byName;

    public AgentToolRegistry(List<AgentTool> tools) {
        byName =
                tools.stream()
                        .collect(
                                Collectors.toUnmodifiableMap(AgentTool::name, Function.identity()));
    }

    public AgentTool lookup(String name) {
        AgentTool tool = byName.get(name);
        if (tool == null) {
            throw new BusinessException("没有这个导购工具");
        }
        return tool;
    }
}
