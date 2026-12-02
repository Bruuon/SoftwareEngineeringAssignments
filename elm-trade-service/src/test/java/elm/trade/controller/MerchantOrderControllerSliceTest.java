package elm.trade.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.LoginUser;
import elm.common.PageResult;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.trade.dto.OrderQuery;
import elm.trade.service.OrderService;
import elm.trade.vo.OrderVO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Collections;

/** 商家订单接口切片测试。商家身份由 Controller 校验，越权由 Service 兜底 */
@WebMvcTest(MerchantOrderController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("商家订单接口 MerchantOrderController")
class MerchantOrderControllerSliceTest {

    private final MockMvc mockMvc;

    @Autowired
    MerchantOrderControllerSliceTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @MockBean private OrderService orderService;

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    // ==================== 订单列表 ====================

    @Test
    @DisplayName("商家查本店订单返回分页结果")
    void list_returnsPagedOrders() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        when(orderService.pageByShop(eq(5L), eq(7L), any(OrderQuery.class)))
                .thenReturn(new PageResult<>(Collections.singletonList(orderVO()), 1L, 1, 10));

        mockMvc.perform(get("/api/v1/merchant/shops/7/orders").param("status", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].orderNo").value("ORD202609150001"));

        verify(orderService).pageByShop(eq(5L), eq(7L), any(OrderQuery.class));
    }

    @Test
    @DisplayName("订单列表：顾客身份返回 403")
    void list_returns403WhenCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));

        mockMvc.perform(get("/api/v1/merchant/shops/7/orders")).andExpect(status().isForbidden());

        verify(orderService, never()).pageByShop(anyLong(), anyLong(), any());
    }

    // ==================== 派送 ====================

    @Test
    @DisplayName("商家派送订单返回 200")
    void dispatch_returns200() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        doNothing().when(orderService).dispatch(5L, 100L);

        mockMvc.perform(post("/api/v1/merchant/orders/100/dispatch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.msg").value("已派送"));

        verify(orderService).dispatch(5L, 100L);
    }

    @Test
    @DisplayName("派送：未登录返回 403")
    void dispatch_returns403WhenAnonymous() throws Exception {
        mockMvc.perform(post("/api/v1/merchant/orders/100/dispatch"))
                .andExpect(status().isForbidden());

        verify(orderService, never()).dispatch(anyLong(), anyLong());
    }

    @Test
    @DisplayName("派送：订单不属于该商家时 Service 抛 403 并透传")
    void dispatch_returns403WhenNotOwner() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        doThrow(new ForbiddenException("无权操作该订单")).when(orderService).dispatch(5L, 100L);

        mockMvc.perform(post("/api/v1/merchant/orders/100/dispatch"))
                .andExpect(status().isForbidden());
    }

    // ==================== 完成 ====================

    @Test
    @DisplayName("商家完成订单返回 200")
    void complete_returns200() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        doNothing().when(orderService).complete(5L, 100L);

        mockMvc.perform(post("/api/v1/merchant/orders/100/complete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.msg").value("已完成"));

        verify(orderService).complete(5L, 100L);
    }

    @Test
    @DisplayName("完成订单：顾客身份返回 403")
    void complete_returns403WhenCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));

        mockMvc.perform(post("/api/v1/merchant/orders/100/complete"))
                .andExpect(status().isForbidden());

        verify(orderService, never()).complete(anyLong(), anyLong());
    }

    private OrderVO orderVO() {
        OrderVO vo = new OrderVO();
        vo.setId(100L);
        vo.setOrderNo("ORD202609150001");
        vo.setShopId(7L);
        vo.setShopName("测试小馆");
        vo.setStatus(2);
        vo.setAmount(new BigDecimal("58.00"));
        vo.setDeliveryFee(new BigDecimal("3.00"));
        vo.setPayableAmount(new BigDecimal("61.00"));
        return vo;
    }
}
