package elm.trade.it;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.api.dto.EscrowOrder;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.trade.service.impl.RefundService;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import javax.annotation.Resource;

class RefundLifecycleTest extends TradeIntegrationTest {
    private static final long ORDER_ID = 101;
    private static final String ORDER_NO = "REFUND-101";
    private static final String CUSTOMER = "/api/v1/orders/101/refund";
    private static final String MERCHANT = "/api/v1/merchant/orders/101/refund";
    private static final String ADMIN = "/api/v1/admin/refunds/101";
    private static final String APPLICATION = """
            {"category":"NOT_RECEIVED","reason":"送餐超时且未收到餐品"}
            """;

    private final RequestPostProcessor customer = as(ALICE);
    private final RequestPostProcessor merchant = as(15, UserRole.MERCHANT);
    private final RequestPostProcessor admin = as(16, UserRole.ADMIN);
    private final EscrowOrder payment = new EscrowOrder(ORDER_NO);

    @Resource private RefundService refunds;

    @Test
    void fulfilsAndReviewsIndependentlyThenPlatformEnforcesRefund() throws Exception {
        seed(3, 2);
        send(CUSTOMER, customer, APPLICATION).andExpect(status().isCreated());
        send(CUSTOMER, customer, APPLICATION).andExpect(status().isConflict());

        mvc.perform(get("/api/v1/merchant/shops/11/orders")
                        .with(merchant).param("orderNo", ORDER_NO).param("refundStatus", "MERCHANT_PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].status").value(3))
                .andExpect(jsonPath("$.data.records[0].refundStatus").value("MERCHANT_PENDING"));

        mvc.perform(post("/api/v1/orders/101/confirm").with(customer)).andExpect(status().isOk());
        verify(wallets, never()).settleOrderEscrow(payment);

        send(MERCHANT + "/review", merchant, decision(false)).andExpect(status().isOk());
        verify(wallets).settleOrderEscrow(payment);

        send(CUSTOMER + "/appeal", customer, "{\"reason\":\"实际未收到餐品\"}")
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/refunds").with(admin).param("pending", "true")
                        .param("orderNo", ORDER_NO).param("shopId", "11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].orderStatus").value(4))
                .andExpect(jsonPath("$.data.records[0].refundStatus").value("PLATFORM_PENDING"));

        send(ADMIN + "/review", admin, decision(true)).andExpect(status().isOk());
        send(ADMIN + "/review", admin, decision(true)).andExpect(status().isConflict());
        verify(wallets).refundAfterSale(payment);

        mvc.perform(get(CUSTOMER).with(customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.order.orderStatus").value(4))
                .andExpect(jsonPath("$.data.order.refundStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.data.merchantReason").value("经核对订单后作出决定"))
                .andExpect(jsonPath("$.data.appealReason").value("实际未收到餐品"))
                .andExpect(jsonPath("$.data.refundedAt").isNotEmpty());
    }

    @Test
    void failedDebitKeepsApplicationOpenAndSuccessfulRefundDisablesCompletion() throws Exception {
        seed(3, 2);
        send(CUSTOMER, customer, APPLICATION).andExpect(status().isCreated());
        doThrow(new BusinessException("付款暂时不可退款")).doNothing()
                .when(wallets).refundAfterSale(payment);
        send(MERCHANT + "/review", merchant, decision(true)).andExpect(status().isConflict());
        mvc.perform(get(MERCHANT).with(merchant))
                .andExpect(jsonPath("$.data.order.refundStatus").value("MERCHANT_PENDING"))
                .andExpect(jsonPath("$.data.merchantReviewedAt").isEmpty());

        send(MERCHANT + "/review", merchant, decision(true)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/merchant/orders/101/complete").with(merchant))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/orders/101").with(customer))
                .andExpect(jsonPath("$.data.status").value(3))
                .andExpect(jsonPath("$.data.refundStatus").value("REFUNDED"));
        verify(wallets, never()).settleOrderEscrow(payment);
    }

    @Test
    void completedOldPaymentHasNoDeadlineAndMerchantTimeoutGoesToPlatform() throws Exception {
        seed(4, 1);
        send(CUSTOMER, customer, APPLICATION).andExpect(status().isCreated());
        jdbc.update("UPDATE order_refunds SET merchant_due_at = '2020-01-01 10:00:00'");
        send(MERCHANT + "/review", merchant, decision(false)).andExpect(status().isConflict());
        refunds.escalateExpired();

        mvc.perform(get(ADMIN).with(admin))
                .andExpect(jsonPath("$.data.order.refundStatus").value("PLATFORM_PENDING"))
                .andExpect(jsonPath("$.data.appealReason").isEmpty());
        send(ADMIN + "/review", admin, decision(false)).andExpect(status().isOk());
        mvc.perform(get(CUSTOMER).with(customer))
                .andExpect(jsonPath("$.data.order.refundStatus").value("PLATFORM_REJECTED"));
        verify(wallets, never()).refundAfterSale(payment);
    }

    @Test
    void refundApisEnforceCustomerOwnershipMerchantOwnershipAndAdminRole() throws Exception {
        seed(3, 1);
        send(CUSTOMER, as(BOB), APPLICATION).andExpect(status().isForbidden());
        send(CUSTOMER, customer, APPLICATION).andExpect(status().isCreated());
        doThrow(new ForbiddenException("无权操作该店铺")).when(shops).assertOwnedBy(SHOP_A, 99L);
        send(MERCHANT + "/review", as(99, UserRole.MERCHANT), decision(true))
                .andExpect(status().isForbidden());
        send(ADMIN + "/review", merchant, decision(true)).andExpect(status().isForbidden());
    }

    private ResultActions send(String url, RequestPostProcessor identity, String payload) throws Exception {
        return mvc.perform(post(url).with(identity).contentType(MediaType.APPLICATION_JSON).content(payload));
    }

    private static String decision(boolean approved) {
        return "{\"approved\":" + approved + ",\"reason\":\"经核对订单后作出决定\"}";
    }

    private void seed(int status, int paymentMethod) {
        jdbc.update("""
                INSERT INTO orders (id, order_no, user_id, shop_id, status, amount, payable_amount,
                                    payment_method, paid_at, consignee, phone, region, address_detail)
                VALUES (?, ?, ?, ?, ?, 25.00, 25.00, ?, '2020-01-01 10:00:00',
                        '顾客', '13800000001', '区域', '地址')
                """, ORDER_ID, ORDER_NO, ALICE, SHOP_A, status, paymentMethod);
    }
}
