package elm.trade.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.trade.vo.CartShopGroupVO;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

class AgentCartSnapshotTest {
    @Test
    void calculatesMinimumOrderGapForSelectedShop() {
        var cart = mock(CartService.class);
        var group = new CartShopGroupVO();
        group.setShopId(42L);
        group.setShopName("面馆");
        group.setTotalAmount(new BigDecimal("18.50"));
        group.setMinOrderAmount(new BigDecimal("20"));
        group.setDeliveryFee(new BigDecimal("3"));
        group.setItems(List.of());
        var other = new CartShopGroupVO();
        other.setShopId(8L);
        when(cart.listGrouped()).thenReturn(List.of(other, group));
        var snapshot = new AgentCartSnapshot(cart, new ObjectMapper());
        var result = snapshot.read(42L);
        assertEquals(1, result.size());
        assertEquals(42, result.at("/0/shopId").asInt());
        assertEquals(1.50, result.at("/0/shortAmount").asDouble());
    }
}
