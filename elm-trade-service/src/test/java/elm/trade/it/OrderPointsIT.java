package elm.trade.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.api.dto.CouponEvaluationDTO;
import elm.api.dto.EscrowPayment;
import elm.api.dto.PointDeduction;
import elm.api.dto.PointDeductionResult;
import elm.api.dto.PointOrderRefund;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.trade.entity.Order;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;

class OrderPointsIT extends TradeIntegrationTest {

    @Test
    void appliesPointsAfterCouponBeforeWalletPaymentAndReturnsThemOnCancellation() throws Exception {
        shop.setMerchantId(90L);
        shop.setDeliveryFee(new BigDecimal("3.00"));
        addDish(ALICE, DISH_A, 2);
        CouponEvaluationDTO coupon = new CouponEvaluationDTO();
        coupon.setCode("CPN");
        coupon.setDiscount(500L);
        when(coupons.evaluate(org.mockito.ArgumentMatchers.eq("CPN"), any())).thenReturn(coupon);
        when(coupons.use(org.mockito.ArgumentMatchers.eq("CPN"), any(), any())).thenReturn(500L);
        when(points.deduct(any())).thenReturn(new PointDeductionResult(500, 500));

        checkout(true)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.discountAmount").value(5))
                .andExpect(jsonPath("$.data.pointCount").value(500))
                .andExpect(jsonPath("$.data.pointDiscountAmount").value(5))
                .andExpect(jsonPath("$.data.payableAmount").value(12.80));

        Order order = orders.selectList(null).get(0);
        assertThat(order.getPayableAmount()).isEqualByComparingTo("12.80");
        assertThat(jdbc.queryForObject("SELECT point_count FROM orders", Integer.class)).isEqualTo(500);
        assertThat(jdbc.queryForObject("SELECT point_discount_amount FROM orders", BigDecimal.class))
                .isEqualByComparingTo("5.00");
        verify(points).deduct(new PointDeduction(order.getOrderNo(), ALICE, 1780, 500));
        verify(wallets).payOrderEscrow(
                new EscrowPayment(order.getOrderNo(), ALICE, 90L, new BigDecimal("12.80")));

        mvc.perform(post("/api/v1/orders/{id}/cancel", order.getId()).with(as(ALICE)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/orders/{id}/cancel", order.getId()).with(as(ALICE)))
                .andExpect(status().isConflict());
        verify(points).refund(new PointOrderRefund(order.getOrderNo()));
    }

    @Test
    void walletFailurePreservesCartAndRollsBackTheLocalOrderAfterPointDeduction() throws Exception {
        shop.setMerchantId(90L);
        addDish(ALICE, DISH_A, 2);
        when(points.deduct(any())).thenReturn(new PointDeductionResult(500, 500));
        doThrow(new BusinessException("钱包可用余额不足")).when(wallets).payOrderEscrow(any());

        checkout(false).andExpect(status().isConflict());

        ArgumentCaptor<PointDeduction> deduction = ArgumentCaptor.forClass(PointDeduction.class);
        verify(points).deduct(deduction.capture());
        assertThat(deduction.getValue().payableCents()).isEqualTo(1980L);
        verify(wallets).payOrderEscrow(
                new EscrowPayment(deduction.getValue().orderNo(), ALICE, 90L, new BigDecimal("14.80")));
        assertThat(orders.selectCount(null)).isZero();
        assertThat(details.selectCount(null)).isZero();
        assertThat(cartOf(ALICE)).hasSize(1);
    }

    @Test
    void returnsSpentPointsWhenAnAfterSalesRefundIsApproved() throws Exception {
        shop.setMerchantId(90L);
        addDish(ALICE, DISH_A, 2);
        when(points.deduct(any())).thenReturn(new PointDeductionResult(500, 500));
        checkout(false).andExpect(status().isCreated());
        Order order = orders.selectList(null).get(0);
        mvc.perform(post("/api/v1/merchant/orders/{id}/dispatch", order.getId())
                        .with(as(90, UserRole.MERCHANT))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/orders/{id}/refund", order.getId()).with(as(ALICE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"NOT_RECEIVED","reason":"餐品未送到"}
                                """))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/merchant/orders/{id}/refund/review", order.getId())
                        .with(as(90, UserRole.MERCHANT)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"approved":true,"reason":"核实后同意退款"}
                                """))
                .andExpect(status().isOk());

        verify(points).refund(new PointOrderRefund(order.getOrderNo()));
    }

    private ResultActions checkout(boolean withCoupon) throws Exception {
        String coupon = withCoupon ? ",\"couponCode\":\"CPN\"" : "";
        return mvc.perform(post("/api/v1/orders").with(as(ALICE)).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"shopId":11,"addressId":31,"paymentMethod":2,"requestedPoints":500%s}
                        """.formatted(coupon)));
    }
}
