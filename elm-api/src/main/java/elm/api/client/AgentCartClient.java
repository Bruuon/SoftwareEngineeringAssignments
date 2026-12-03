package elm.api.client;

import com.fasterxml.jackson.databind.JsonNode;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "elm-trade-service", contextId = "agentCart")
public interface AgentCartClient {
    @GetMapping("/internal/trade/agent/cart")
    JsonNode snapshot(@RequestParam(value = "shopId", required = false) Long shopId);
}
