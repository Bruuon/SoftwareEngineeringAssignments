package elm.agent;

import com.fasterxml.jackson.databind.JsonNode;
import elm.common.Result;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/agent")
public class AgentController {
    public AgentController(AgentServiceImpl agent, ConversationStore sessions) {
    }

    public record Message(String message, Long currentShopId) {}

    @GetMapping("/status")
    public Result<JsonNode> status() {
        throw new UnsupportedOperationException("TODO");
    }

    @PostMapping("/sessions/{sessionId}/messages")
    public Result<JsonNode> reply(@PathVariable String sessionId, @RequestBody Message message) {
        throw new UnsupportedOperationException("TODO");
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public Result<List<JsonNode>> history(@PathVariable String sessionId) {
        throw new UnsupportedOperationException("TODO");
    }

    @DeleteMapping("/sessions/{sessionId}")
    public Result<Void> clear(@PathVariable String sessionId) {
        throw new UnsupportedOperationException("TODO");
    }
}
