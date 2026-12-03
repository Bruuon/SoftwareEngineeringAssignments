package elm.trade.controller;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AgentCartControllerTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AgentCartController()).build();

    @Test
    void unknownShopReturnsEmptySnapshot() throws Exception {
        mvc.perform(get("/internal/trade/agent/cart")
                        .param("shopId", "999999")
                        .header("X-User-Id", "101")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }
}
