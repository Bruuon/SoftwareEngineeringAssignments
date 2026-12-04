package elm.shop.controller;

import com.fasterxml.jackson.databind.JsonNode;

import elm.api.client.AgentMenuClient;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.shop.service.AgentMenuSnapshot;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AgentMenuController implements AgentMenuClient {
    private final AgentMenuSnapshot snapshot;

    @Override
    public JsonNode snapshot(Long shopId) {
        UserContext.requireRole(UserRole.CUSTOMER, "仅顾客可查询导购信息");
        return snapshot.read(shopId);
    }
}
