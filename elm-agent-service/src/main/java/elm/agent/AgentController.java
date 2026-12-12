package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;

import elm.common.Result;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent")
public class AgentController {
    private final AgentServiceImpl agent;
    private final ConversationStore sessions;

    public AgentController(AgentServiceImpl agent, ConversationStore sessions) {
        this.agent = agent;
        this.sessions = sessions;
    }

    /** includeContexts 供离线评测使用，为 true 时响应附带本次检索到的证据。 */
    public record Message(String message, Long currentShopId, Boolean includeContexts) {}

    @GetMapping("/status")
    public Result<JsonNode> status() {
        customer();
        return Result.success(agent.status());
    }

    @PostMapping("/sessions/{sessionId}/messages")
    public Result<JsonNode> reply(@PathVariable String sessionId, @RequestBody Message message) {
        long user = customer();
        if (message.message() == null || message.message().isBlank()) {
            throw new elm.common.exception.ParamException("请输入问题");
        }
        return Result.success(
                agent.reply(
                        user,
                        sessionId,
                        message.message().strip(),
                        message.currentShopId(),
                        Boolean.TRUE.equals(message.includeContexts())));
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public Result<List<JsonNode>> history(@PathVariable String sessionId) {
        return Result.success(sessions.history(customer(), sessionId));
    }

    @DeleteMapping("/sessions/{sessionId}")
    public Result<Void> clear(@PathVariable String sessionId) {
        sessions.clear(customer(), sessionId);
        return Result.success(null);
    }

    private long customer() {
        return elm.common.UserContext.requireRole(elm.common.UserRole.CUSTOMER, "仅顾客可使用点餐助手");
    }
}
