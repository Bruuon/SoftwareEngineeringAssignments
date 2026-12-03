package elm.trade.controller;

import com.fasterxml.jackson.databind.JsonNode;
import elm.api.client.AgentCartClient;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AgentCartController implements AgentCartClient {
    @Override
    public JsonNode snapshot(Long shopId) {
        throw new UnsupportedOperationException("TODO");
    }
}
