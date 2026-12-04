package elm.trade.controller;

import com.fasterxml.jackson.databind.JsonNode;

import elm.api.client.AgentCartClient;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.trade.service.AgentCartSnapshot;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AgentCartController implements AgentCartClient {
    private final AgentCartSnapshot snapshot;

    @Override
    public JsonNode snapshot(Long shopId) {
        UserContext.requireRole(UserRole.CUSTOMER, "仅顾客可查询导购信息");
        return snapshot.read(shopId);
    }
}
