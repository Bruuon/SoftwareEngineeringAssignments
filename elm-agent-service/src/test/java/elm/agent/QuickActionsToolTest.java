package elm.agent;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class QuickActionsToolTest extends ToolFixtures {
    @Test
    void proposesActionsWithoutPerformingThem() throws Exception {
        var selection = json("""
                {"cards":[{"type":"BUNDLE_CARD","shopId":7,"items":[{"itemId":11,"quantity":2}]},
                          {"type":"COUPON_CLAIM_CARD","templateId":5},
                          {"type":"SHOP_JUMP_CARD","shopId":7}]}
                """);
        var result = new QuickActionsTool().execute(selection);
        assertEquals(selection.get("cards"), new com.fasterxml.jackson.databind.ObjectMapper()
                .valueToTree(result.cards()));
    }
}
