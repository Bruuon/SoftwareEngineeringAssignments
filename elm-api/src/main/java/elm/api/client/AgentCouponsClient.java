package elm.api.client;

import com.fasterxml.jackson.databind.JsonNode;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "elm-coupon-service", contextId = "agentCoupons")
public interface AgentCouponsClient {
    @GetMapping("/internal/coupon/agent/coupons")
    JsonNode snapshot(@RequestParam(value = "shopId", required = false) Long shopId);
}
