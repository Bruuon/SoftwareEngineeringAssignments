package elm.coupon.controller;

import com.fasterxml.jackson.databind.JsonNode;

import elm.api.client.AgentCouponsClient;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.coupon.service.AgentCouponsSnapshot;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AgentCouponsController implements AgentCouponsClient {
    private final AgentCouponsSnapshot snapshot;

    @Override
    public JsonNode snapshot(Long shopId) {
        UserContext.requireRole(UserRole.CUSTOMER, "仅顾客可查询导购信息");
        return snapshot.read(shopId);
    }
}
