package elm.trade.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.LoginUser;
import elm.common.OrderStatus;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.trade.service.OrderService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

class OrderCompletionOutboxIT extends TradeIntegrationTest {

    @Autowired private OrderService orderService;

    @Test
    void customerConfirmationRecordsTheCompletionWithTheOriginalGoodsAmount() throws Exception {
        seedOrder();

        mvc.perform(post("/api/v1/orders/101/confirm").with(as(ALICE))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/orders/101/confirm").with(as(ALICE))).andExpect(status().isConflict());

        assertCompletionQueued();
        assertThat(jdbc.queryForList("""
                SELECT amount_cents FROM order_completed_outbox WHERE order_no = 'POINT-101'
                """, Long.class)).containsExactly(2350L);
        assertThat(jdbc.queryForList("""
                SELECT outbox.completed_at FROM order_completed_outbox outbox
                JOIN orders o ON outbox.order_no = o.order_no
                WHERE o.completed_at = outbox.completed_at
                """, java.time.LocalDateTime.class)).hasSize(1);
    }

    @Test
    void merchantCompletionEnqueuesTheSameEvent() throws Exception {
        seedOrder();

        mvc.perform(post("/api/v1/merchant/orders/101/complete").with(as(15, UserRole.MERCHANT)))
                .andExpect(status().isOk());

        assertCompletionQueued();
    }

    @Test
    void rollsBackOrderCompletionIfOutboxInsertFails() {
        seedOrder();
        jdbc.execute("ALTER TABLE order_completed_outbox ADD CONSTRAINT deny_point_event CHECK (amount_cents < 0)");
        UserContext.setCurrentUser(new LoginUser(ALICE, UserRole.CUSTOMER));
        try {
            assertThatThrownBy(() -> orderService.confirm(101L)).isInstanceOf(DataIntegrityViolationException.class);
            assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id = 101", Integer.class))
                    .isEqualTo(OrderStatus.DISPATCHED);
            assertThat(jdbc.queryForList("SELECT order_no FROM order_completed_outbox", String.class))
                    .isEmpty();
        } finally {
            UserContext.remove();
            jdbc.execute("ALTER TABLE order_completed_outbox DROP CONSTRAINT deny_point_event");
        }
    }

    private void assertCompletionQueued() {
        assertThat(jdbc.queryForList("""
                SELECT user_id FROM order_completed_outbox WHERE order_no = 'POINT-101'
                """, Long.class)).containsExactly(ALICE);
    }

    private void seedOrder() {
        jdbc.update("""
                INSERT INTO orders
                    (id, order_no, user_id, shop_id, status, amount, discount_amount, delivery_fee,
                     payable_amount, consignee, phone, region, address_detail)
                VALUES (101, 'POINT-101', ?, ?, ?, 23.50, 5.00, 3.00, 21.50, 'Ada', '10000', 'Region', 'Street')
                """, ALICE, SHOP_A, OrderStatus.DISPATCHED);
    }
}
