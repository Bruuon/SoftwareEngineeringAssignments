package elm.trade.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.auth.IdentityFilter;
import elm.trade.service.AgentCartSnapshot;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AgentCartControllerTest {
    private final ObjectMapper json = new ObjectMapper();
    private final AgentCartSnapshot snapshot =
            new AgentCartSnapshot(mock(elm.trade.service.CartService.class), json);
    private final MockMvc mvc =
            MockMvcBuilders.standaloneSetup(new AgentCartController(snapshot))
                    .addFilters(new IdentityFilter(json))
                    .build();

    @Test
    void unknownShopReturnsEmptySnapshot() throws Exception {
        mvc.perform(
                        get("/internal/trade/agent/cart")
                                .param("shopId", "999999")
                                .header("X-User-Id", "101")
                                .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }
}
