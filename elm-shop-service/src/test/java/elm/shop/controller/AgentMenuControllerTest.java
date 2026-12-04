package elm.shop.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.auth.IdentityFilter;
import elm.shop.service.AgentMenuSnapshot;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AgentMenuControllerTest {
    private final elm.shop.service.ShopCatalog catalog = mock(elm.shop.service.ShopCatalog.class);
    private final ObjectMapper json = new ObjectMapper();
    private final AgentMenuSnapshot snapshot =
            new AgentMenuSnapshot(
                    catalog,
                    mock(elm.shop.service.DishService.class),
                    mock(elm.shop.service.SetmealService.class),
                    mock(elm.shop.service.ProductFlavors.class),
                    json);
    private final MockMvc mvc =
            MockMvcBuilders.standaloneSetup(new AgentMenuController(snapshot))
                    .addFilters(new IdentityFilter(json))
                    .build();

    @Test
    void unknownShopReturnsEmptySnapshot() throws Exception {
        when(catalog.getCustomerShopDetail(999999L))
                .thenThrow(new elm.common.exception.NotFoundException("店铺不存在"));
        mvc.perform(
                        get("/internal/shop/agent/menu")
                                .param("shopId", "999999")
                                .header("X-User-Id", "101")
                                .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }
}
