package elm.coupon.controller;

import com.fasterxml.jackson.databind.JsonNode;
import elm.api.client.AgentCouponsClient;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AgentCouponsController implements AgentCouponsClient {
    @Override
    public JsonNode snapshot(Long shopId) {
        throw new UnsupportedOperationException("TODO");
    }
}
