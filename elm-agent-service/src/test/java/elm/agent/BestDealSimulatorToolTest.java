package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BestDealSimulatorToolTest extends ToolFixtures {
    final BestDealSimulatorTool tool = new BestDealSimulatorTool(menu, coupons);

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "FREE_DELIVERY,36.00",
        "FULL_REDUCTION,34.00",
        "DISCOUNT,31.80"
    })
    void computesEachCouponAgainstTheSameBasket(String kind, String expected) throws Exception {
        when(coupons.snapshot(7L))
                .thenReturn(
                        json(
                                        """
{"owned":[{"code":"ONE","kind":"%s","threshold":30,"amount":5,"rate":0.8}],
 "claimable":[]}
"""
                                        .formatted(kind)));
        var payable = tool.execute(order(2)).data().required("payableAmount").decimalValue();
        assertEquals(0, payable.compareTo(new java.math.BigDecimal(expected)));
    }

    @BeforeEach
    void loadShop() throws Exception {
        when(menu.snapshot(7L)).thenReturn(shops());
        when(coupons.snapshot(7L)).thenReturn(json("{\"owned\":[],\"claimable\":[]}"));
    }

    @Test
    void suggestsAvailableItemThatExactlyClosesMinimum() throws Exception {
        var result = tool.execute(order(1)).data();
        assertEquals(2, result.required("shortAmount").decimalValue().intValueExact());
        assertEquals(12, result.at("/suggestions/0/itemId").asInt());
    }

    @Test
    void addsDeliveryToRealMenuPriceWithoutCoupons() throws Exception {
        var result = tool.execute(order(2)).data();
        assertEquals(39, result.required("payableAmount").decimalValue().intValueExact());
    }

    @Test
    void comparesOwnedDiscountAndFreeDeliveryAgainstNewOffer() throws Exception {
        when(coupons.snapshot(7L))
                .thenReturn(
                        json(
                                """
{"owned":[{"code":"FULL","kind":"FULL_REDUCTION","threshold":30,"amount":5},
          {"code":"SHIP","kind":"FREE_DELIVERY"},
          {"code":"RATE","kind":"DISCOUNT","rate":0.8}],
 "claimable":[{"templateId":9,"kind":"FULL_REDUCTION","threshold":35,"amount":10}]}
"""));
        var result = tool.execute(order(2));
        assertEquals(29, result.data().required("payableAmount").decimalValue().intValueExact());
        assertTrue(result.cards().stream().anyMatch(card -> card.path("templateId").asInt() == 9));
    }

    @Test
    void addingTwoYuanCanUnlockLargerDiscount() throws Exception {
        when(coupons.snapshot(7L))
                .thenReturn(
                        json(
                                """
{"owned":[{"code":"MORE","kind":"FULL_REDUCTION","threshold":38,"amount":8}],
 "claimable":[]}
"""));
        var result = tool.execute(order(2)).data();
        assertEquals(33, result.at("/bestBundle/payableAmount").decimalValue().intValueExact());
        assertEquals(
                12,
                result.at("/bestBundle/items").findValues("itemId").stream()
                        .mapToInt(node -> node.asInt())
                        .filter(id -> id == 12)
                        .findFirst()
                        .orElseThrow());
    }
}
