package elm.api.client;

import com.fasterxml.jackson.databind.JsonNode;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "elm-shop-service", contextId = "agentMenu")
public interface AgentMenuClient {
    @GetMapping("/internal/shop/agent/menu")
    JsonNode snapshot(@RequestParam(value = "shopId", required = false) Long shopId);
}
