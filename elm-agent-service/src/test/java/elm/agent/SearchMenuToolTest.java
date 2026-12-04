package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

class SearchMenuToolTest extends ToolFixtures {
    final SearchMenuTool tool = new SearchMenuTool(menu);

    @Test
    void searchesOnlyAffordableAvailableMatchesAtOpenShops() throws Exception {
        when(menu.snapshot(null)).thenReturn(shops());
        var result =
                tool.execute(
                                json(
                                        """
                                        {"keyword":"牛肉","maxPrice":20}
                                        """))
                        .data();
        assertEquals(
                java.util.List.of(11),
                result.findValues("itemId").stream().map(node -> node.intValue()).toList());
    }

    @Test
    void excludesPaidDeliveryClosedAndEmptyShops() throws Exception {
        when(menu.snapshot(null)).thenReturn(shops());
        var result = tool.execute(json("{\"freeDeliveryOnly\":true}")).data();
        assertTrue(result.findValues("shopId").isEmpty());
    }

    @Test
    void scopedMenuPreservesAvailableSetmeals() throws Exception {
        when(menu.snapshot(7L)).thenReturn(shops());
        var data = tool.execute(json("{\"shopId\":7}")).data();
        assertTrue(data.findValuesAsText("name").contains("牛肉套餐"));
        verify(menu).snapshot(7L);
    }

    @Test
    void excludesSpicyItemsWhenCustomerAvoidsChili() throws Exception {
        when(menu.snapshot(null))
                .thenReturn(
                        json(
                                """
                                [{"shopId":7,"open":true,"items":[
                                  {"itemId":1,"name":"香辣鸡饭","price":15,"stock":2,"onSale":true},
                                  {"itemId":2,"name":"清淡鸡饭","price":16,"stock":2,"onSale":true}]}]
                                """));
        var result =
                tool.execute(
                                json(
                                        """
                                        {"keyword":"鸡饭","excludeKeywords":["辣"]}
                                        """))
                        .data();
        assertEquals(java.util.List.of("清淡鸡饭"), result.findValuesAsText("name"));
    }

    @Test
    void reportsSinglePortionMinimumBeforeAddingDeliveryFee() throws Exception {
        when(menu.snapshot(7L)).thenReturn(shops());
        var data =
                tool.execute(
                                json(
                                        """
                                        {"shopId":7,"keyword":"牛肉"}
                                        """))
                        .data();
        var dish = data.at("/0/items/0");
        assertEquals(2, dish.required("shortOfMinimumForOne").asInt());
        assertFalse(dish.has("singlePortionDeliveredPrice"));
        var meal = data.at("/0/items/1");
        assertEquals(0, meal.required("shortOfMinimumForOne").asInt());
        assertEquals(32, meal.required("singlePortionDeliveredPrice").asInt());
    }
}
