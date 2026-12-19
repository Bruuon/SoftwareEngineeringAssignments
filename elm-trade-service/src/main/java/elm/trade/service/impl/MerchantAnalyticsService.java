package elm.trade.service.impl;

import elm.api.client.ShopClient;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.vo.MerchantAnalyticsVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MerchantAnalyticsService {

    private final OrderMapper orderMapper;
    private final OrderDetailMapper orderDetailMapper;
    private final ShopClient shopClient;
    private final Clock clock;

    public MerchantAnalyticsVO summarize(Long merchantId, Long shopId, Integer requestedDays) {
        return new MerchantAnalyticsVO(
                shopId,
                7,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                0,
                0,
                0,
                0,
                0,
                0,
                BigDecimal.ZERO,
                0.0,
                List.of(),
                List.of());
    }
}
