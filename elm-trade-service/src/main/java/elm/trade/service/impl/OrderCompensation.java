package elm.trade.service.impl;

import elm.api.client.CouponClient;
import elm.api.client.PointClient;
import elm.api.client.WalletClient;
import elm.trade.domain.PreparedOrder;
import elm.trade.entity.Order;
import elm.trade.service.StockReservation;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

/** 下单链路失败或订单取消时的资金、优惠与库存补偿。 */
@Component
@RequiredArgsConstructor
public class OrderCompensation {

    private final StockReservation stockReservation;
    private final WalletClient walletClient;
    private final CouponClient couponClient;
    private final PointClient points;

    public void releaseBenefits(Order order) {
        throw new UnsupportedOperationException();
    }

    public void rollback(PreparedOrder prepared) {
        throw new UnsupportedOperationException();
    }
}
