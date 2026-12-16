package elm.trade.service.impl;

import elm.api.client.CouponClient;
import elm.api.client.PointClient;
import elm.api.client.WalletClient;
import elm.api.dto.EscrowOrder;
import elm.api.dto.PointOrderRefund;
import elm.trade.domain.PaymentMethod;
import elm.trade.domain.PreparedOrder;
import elm.trade.entity.Order;
import elm.trade.service.StockReservation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

/** 下单链路失败或订单取消时的资金、优惠与库存补偿。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderCompensation {

    private final StockReservation stockReservation;
    private final WalletClient walletClient;
    private final CouponClient couponClient;
    private final PointClient points;

    /** 退回已发生的资金与优惠：红包、积分、钱包托管。 */
    public void releaseBenefits(Order order) {
        if (order == null) {
            return;
        }
        if (order.getCouponCode() != null && !order.getCouponCode().isEmpty()) {
            try {
                couponClient.release(order.getCouponCode(), order.getId());
            } catch (RuntimeException ex) {
                log.warn("退回红包失败 couponCode={} orderId={}", order.getCouponCode(), order.getId(), ex);
            }
        }
        if (PaymentMethod.usesWallet(order.getPaymentMethod())) {
            try {
                walletClient.refundOrderEscrow(new EscrowOrder(order.getOrderNo()));
            } catch (RuntimeException ex) {
                log.warn("退回钱包托管失败 orderNo={}", order.getOrderNo(), ex);
            }
        }
        if (order.usedPoints()) {
            try {
                points.refund(new PointOrderRefund(order.getOrderNo()));
            } catch (RuntimeException ex) {
                log.warn("退回积分失败 orderNo={}", order.getOrderNo(), ex);
            }
        }
    }

    /** 回补 Redis 库存并退回资金与优惠。 */
    public void rollback(PreparedOrder prepared) {
        if (prepared == null) {
            return;
        }
        stockReservation.release(prepared.reservationId());
        releaseBenefits(prepared.order());
    }
}
