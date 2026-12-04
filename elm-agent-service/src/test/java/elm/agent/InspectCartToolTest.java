package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

class InspectCartToolTest extends ToolFixtures {
    @Test
    void readsCurrentCustomersCartForRequestedShop() throws Exception {
        var snapshot =
                json(
                        """
                        [{"shopId":7,"shortAmount":2,"items":[{"itemId":11,"quantity":1}]}]
                        """);
        when(cart.snapshot(7L)).thenReturn(snapshot);
        assertEquals(snapshot, new InspectCartTool(cart).execute(json("{\"shopId\":7}")).data());
        verify(cart).snapshot(7L);
    }

    @Test
    void returnsEmptyCartWithoutInventingItems() throws Exception {
        when(cart.snapshot(null)).thenReturn(json("[]"));
        assertEquals(json("[]"), new InspectCartTool(cart).execute(json("{}")).data());
    }
}
