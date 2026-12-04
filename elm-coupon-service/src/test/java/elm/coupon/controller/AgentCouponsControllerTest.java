package elm.coupon.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.auth.IdentityFilter;
import elm.coupon.service.AgentCouponsSnapshot;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AgentCouponsControllerTest {
    private final ObjectMapper json = new ObjectMapper();
    private final AgentCouponsSnapshot snapshot =
            new AgentCouponsSnapshot(
                    mock(elm.coupon.service.CouponQueryService.class),
                    mock(elm.coupon.service.CouponTemplateService.class),
                    java.time.Clock.systemUTC());
    private final MockMvc mvc =
            MockMvcBuilders.standaloneSetup(new AgentCouponsController(snapshot))
                    .addFilters(new IdentityFilter(json))
                    .build();

    @Test
    void unknownShopReturnsEmptySnapshot() throws Exception {
        mvc.perform(
                        get("/internal/coupon/agent/coupons")
                                .param("shopId", "999999")
                                .header("X-User-Id", "101")
                                .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"owned\":[],\"claimable\":[]}"));
    }
}
