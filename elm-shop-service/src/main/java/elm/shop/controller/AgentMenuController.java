package elm.shop.controller;

import com.fasterxml.jackson.databind.JsonNode;
import elm.api.client.AgentMenuClient;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AgentMenuController implements AgentMenuClient {
    @Override
    public JsonNode snapshot(Long shopId) {
        throw new UnsupportedOperationException("TODO");
    }
}
