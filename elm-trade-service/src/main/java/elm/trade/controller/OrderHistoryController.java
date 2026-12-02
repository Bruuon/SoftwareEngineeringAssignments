package elm.trade.controller;

import elm.api.client.TradeClient;
import elm.trade.service.impl.OrderHistoryService;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class OrderHistoryController implements TradeClient {

    private final OrderHistoryService orderHistory;

    @Override
    public boolean hasOrders(Long userId) {
        return orderHistory.hasOrders(userId);
    }
}
