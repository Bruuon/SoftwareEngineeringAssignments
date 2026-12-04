package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

class AvailableCouponsToolTest extends ToolFixtures {
    final AvailableCouponsTool tool = new AvailableCouponsTool(coupons);

    @Test
    void keepsOwnedAndClaimableOffersSeparate() throws Exception {
        var snapshot =
                json(
                        """
                        {"owned":[{"code":"MINE","threshold":20,"amount":4}],
                         "claimable":[{"templateId":4,"shopId":7,"amount":6}]}
                        """);
        when(coupons.snapshot(7L)).thenReturn(snapshot);
        var result = tool.execute(json("{\"shopId\":7}")).data();
        assertEquals("MINE", result.at("/owned/0/code").asText());
        assertEquals(4, result.at("/claimable/0/templateId").asInt());
    }

    @Test
    void emptyWalletHasNoClaimActions() throws Exception {
        when(coupons.snapshot(null)).thenReturn(json("{\"owned\":[],\"claimable\":[]}"));
        assertTrue(tool.execute(json("{}")).cards().isEmpty());
    }

    @Test
    void excludesUsedOwnedCouponsAndPreviouslyClaimedTemplates() throws Exception {
        when(coupons.snapshot(7L))
                .thenReturn(
                        json(
                                """
{"owned":[{"code":"USED","used":true},{"code":"READY","used":false}],
 "claimable":[{"templateId":4,"claimed":true},{"templateId":8,"claimed":false}]}
"""));
        var result =
                tool.execute(
                                json(
                                        """
                                        {"shopId":7}
                                        """))
                        .data();
        assertEquals(java.util.List.of("READY"), result.findValuesAsText("code"));
        assertEquals(java.util.List.of("8"), result.findValuesAsText("templateId"));
    }
}
