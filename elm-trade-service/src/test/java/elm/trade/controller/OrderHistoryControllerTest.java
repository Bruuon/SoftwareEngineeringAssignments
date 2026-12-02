package elm.trade.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import elm.trade.service.impl.OrderHistoryService;

import org.junit.jupiter.api.Test;

class OrderHistoryControllerTest {

    @Test
    void reportsOrderHistoryForRequestedUser() {
        OrderHistoryService history = mock(OrderHistoryService.class);
        when(history.hasOrders(7L)).thenReturn(true);
        assertThat(new OrderHistoryController(history).hasOrders(7L)).isTrue();
    }
}
