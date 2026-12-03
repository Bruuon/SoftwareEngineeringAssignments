package elm.coupon.controller;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AgentCouponsControllerTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AgentCouponsController()).build();

    @Test
    void unknownShopReturnsEmptySnapshot() throws Exception {
        mvc.perform(get("/internal/coupon/agent/coupons")
                        .param("shopId", "999999")
                        .header("X-User-Id", "101")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"owned\":[],\"claimable\":[]}"));
    }
}
