package elm.trade.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;

import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.trade.dto.CreateOrderDTO;
import elm.trade.service.OrderService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class OrderRollbackIT extends TradeIntegrationTest {

    @Test
    void create_rollsBackWhenSecondDetailCannotBeInserted(@Autowired OrderService service)
            throws Exception {
        addDish(ALICE, DISH_A, 1);
        addDish(ALICE, DISH_A2, 1);
        // 第二条明细违反约束，在订单和第一条明细已经写入后触发数据库异常。
        jdbc.execute(
                "ALTER TABLE order_details ADD CONSTRAINT test_rejected_dish CHECK (dish_id <>"
                        + " 22)");
        CreateOrderDTO dto = new CreateOrderDTO();
        dto.setShopId(SHOP_A);
        dto.setAddressId(ADDRESS);
        UserContext.setCurrentUser(new LoginUser(ALICE, UserRole.CUSTOMER));
        try {
            // 消费端写明细失败会回滚整单，同步链路收到投递失败后回滚预扣并返回业务异常
            assertThrows(BusinessException.class, () -> service.create(dto));
        } finally {
            UserContext.remove();
            jdbc.execute("ALTER TABLE order_details DROP CONSTRAINT test_rejected_dish");
        }

        assertEquals(0, orders.selectCount(null));
        assertEquals(0, details.selectCount(null));
        assertEquals(2, cartOf(ALICE).size());
        verify(stockReservation).release("reservation-1");
    }
}
