package elm.trade.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.trade.entity.ShoppingCartItem;

import org.junit.jupiter.api.Test;

import java.util.List;

class CartIT extends TradeIntegrationTest {

    @Test
    void addItem_twice_accumulatesOneRow() throws Exception {
        addDish(ALICE, DISH_A, 1);
        addDish(ALICE, DISH_A, 1);
        List<ShoppingCartItem> rows = cartOf(ALICE);
        assertEquals(1, rows.size());
        assertEquals(2, rows.get(0).getQuantity());
    }

    @Test
    void clear_doesNotTouchOtherUser() throws Exception {
        addDish(ALICE, DISH_A, 1);
        addDish(BOB, DISH_A, 1);
        mvc.perform(delete("/api/v1/cart-items").with(as(ALICE))).andExpect(status().isNoContent());
        assertEquals(0, cartOf(ALICE).size());
        assertEquals(1, cartOf(BOB).size());
    }

    @Test
    void clear_byShop_keepsOtherShop() throws Exception {
        addDish(ALICE, DISH_A, 2);
        addDish(ALICE, DISH_B, 1);
        mvc.perform(
                        delete("/api/v1/cart-items")
                                .with(as(ALICE))
                                .param("shopId", String.valueOf(SHOP_A)))
                .andExpect(status().isNoContent());
        assertEquals(1, cartOf(ALICE).size());
        assertEquals(SHOP_B, cartOf(ALICE).get(0).getShopId());
    }

    @Test
    void list_marksUnlistedDishUnavailable() throws Exception {
        addDish(ALICE, DISH_A, 1);
        dish.setStatus(0);
        mvc.perform(get("/api/v1/cart-items").with(as(ALICE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].items[0].available").value(false));
    }
}
