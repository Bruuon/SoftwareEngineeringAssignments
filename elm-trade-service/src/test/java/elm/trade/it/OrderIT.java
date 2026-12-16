package elm.trade.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.exception.BusinessException;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.math.BigDecimal;

class OrderIT extends TradeIntegrationTest {

    @Test
    void create_clearsCartAndWritesDetails() throws Exception {
        addDish(ALICE, DISH_A, 1);
        addDish(ALICE, DISH_A2, 1);
        order(ALICE, SHOP_A).andExpect(status().isCreated());
        assertEquals(2, details.selectCount(null));
        assertEquals(0, cartOf(ALICE).size());
    }

    @Test
    void create_crossShop_keepsOtherShopCart() throws Exception {
        addDish(ALICE, DISH_A, 1);
        addDish(ALICE, DISH_A2, 1);
        addDish(ALICE, DISH_B, 1);
        order(ALICE, SHOP_A).andExpect(status().isCreated());
        assertEquals(2, details.selectCount(null));
        assertEquals(1, cartOf(ALICE).size());
        assertEquals(SHOP_B, cartOf(ALICE).get(0).getShopId());
    }

    @Test
    void create_requestsStockFromCatalog() throws Exception {
        addDish(ALICE, DISH_A, 3);
        order(ALICE, SHOP_A).andExpect(status().isCreated());
        verify(shops).deductStock(DISH_A, 3);
    }

    @Test
    void create_outOfStock_leavesTradeTablesUnchanged() throws Exception {
        addDish(ALICE, DISH_A, 3);
        doThrow(new BusinessException("库存不足"))
                .when(stockReservation)
                .reserve(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
        order(ALICE, SHOP_A)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("库存不足"));
        assertEquals(0, orders.selectCount(null));
        assertEquals(0, details.selectCount(null));
        assertEquals(1, cartOf(ALICE).size());
    }

    @Test
    void create_withoutIdentity_returns401() throws Exception {
        mvc.perform(
                        post("/api/v1/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"shopId\":11,\"addressId\":31}"))
                .andExpect(status().isUnauthorized());
        assertEquals(0, orders.selectCount(null));
    }

    @Test
    void list_showsOnlyOwnOrders() throws Exception {
        addDish(ALICE, DISH_A, 1);
        addDish(BOB, DISH_A2, 1);
        order(ALICE, SHOP_A).andExpect(status().isCreated());
        order(BOB, SHOP_A).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/orders").with(as(ALICE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].consignee").value("张三"));
    }

    @Test
    void create_appliesShopFees() throws Exception {
        shop.setMinOrderAmount(new BigDecimal("25.00"));
        shop.setDeliveryFee(new BigDecimal("3.00"));
        addDish(ALICE, DISH_A, 2);
        order(ALICE, SHOP_A)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("未达起送价，还差 5.20 元"));
        addDish(ALICE, DISH_A2, 1);
        order(ALICE, SHOP_A)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.deliveryFee").value(3.00))
                .andExpect(jsonPath("$.data.payableAmount").value(34.80));
    }
}
