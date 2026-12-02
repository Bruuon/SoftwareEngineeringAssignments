package elm.api.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "elm-trade-service")
public interface TradeClient {

    @GetMapping("/internal/trade/customers/{userId}/has-orders")
    boolean hasOrders(@PathVariable("userId") Long userId);
}
