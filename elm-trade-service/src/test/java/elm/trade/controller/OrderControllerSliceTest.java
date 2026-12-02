package elm.trade.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.api.dto.CouponOptionDTO;
import elm.common.ItemType;
import elm.common.OrderStatus;
import elm.common.PageResult;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.trade.dto.CreateOrderDTO;
import elm.trade.dto.OrderQuery;
import elm.trade.service.OrderService;
import elm.trade.vo.OrderDetailVO;
import elm.trade.vo.OrderItemVO;
import elm.trade.vo.OrderVO;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

/**
 * 订单接口切片测试。只加载 Web 层，OrderService 被 @MockBean 隔离， 断言的是 HTTP 契约：URI 形状、方法语义、状态码、响应体结构。 业务分支已在
 * OrderServiceImplTest 覆盖，这里不重复。
 *
 * <p>addFilters = false：登录校验是过滤器的职责，由 LoginCheckFilterTest 单独覆盖。
 */
@WebMvcTest(OrderController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("订单接口 OrderController")
class OrderControllerSliceTest {

    private final MockMvc mockMvc;

    private final ObjectMapper objectMapper;

    @Autowired
    OrderControllerSliceTest(MockMvc mockMvc, ObjectMapper objectMapper) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
    }

    @MockBean private OrderService orderService;

    @Test
    void confirmReceiptDelegatesToOrderService() throws Exception {
        mockMvc.perform(post("/api/v1/orders/60/confirm"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(1));
        verify(orderService).confirm(60L);
    }

    // ---------------- 下单 ----------------

    @Test
    @DisplayName("下单成功返回 201 与订单号")
    void create_returns201WithOrder() throws Exception {
        when(orderService.create(any(CreateOrderDTO.class))).thenReturn(orderVO());

        mockMvc.perform(
                        post("/api/v1/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(orderDTO())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.orderNo").value("1234567890"))
                .andExpect(jsonPath("$.data.status").value(OrderStatus.PENDING_DISPATCH));
    }

    @Test
    @DisplayName("响应体固定为 code、msg、data 三个字段")
    void create_returnsThreeFieldBody() throws Exception {
        when(orderService.create(any(CreateOrderDTO.class))).thenReturn(orderVO());

        mockMvc.perform(
                        post("/api/v1/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(orderDTO())))
                .andExpect(jsonPath("$.code").exists())
                .andExpect(jsonPath("$.msg").exists())
                .andExpect(jsonPath("$.data").exists());
    }

    @Test
    @DisplayName("未指定店铺返回 400")
    void create_returns400WhenShopIdMissing() throws Exception {
        when(orderService.create(any(CreateOrderDTO.class)))
                .thenThrow(new ParamException("shopId 不能为空"));

        mockMvc.perform(
                        post("/api/v1/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"addressId\":30}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    @DisplayName("购物车为空返回 409")
    void create_returns409WhenCartEmpty() throws Exception {
        when(orderService.create(any(CreateOrderDTO.class)))
                .thenThrow(new BusinessException("该店铺的购物车为空，不能下单"));

        mockMvc.perform(
                        post("/api/v1/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(orderDTO())))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("店铺打烊返回 409")
    void create_returns409WhenShopClosed() throws Exception {
        when(orderService.create(any(CreateOrderDTO.class)))
                .thenThrow(new BusinessException("该店铺临时闭店中，不可下单"));

        mockMvc.perform(
                        post("/api/v1/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(orderDTO())))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("库存不足返回 409")
    void create_returns409WhenOutOfStock() throws Exception {
        when(orderService.create(any(CreateOrderDTO.class)))
                .thenThrow(new BusinessException("库存不足"));

        mockMvc.perform(
                        post("/api/v1/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(orderDTO())))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("收货地址不存在返回 404")
    void create_returns404WhenAddressMissing() throws Exception {
        when(orderService.create(any(CreateOrderDTO.class)))
                .thenThrow(new NotFoundException("收货地址不存在"));

        mockMvc.perform(
                        post("/api/v1/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(orderDTO())))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("使用他人收货地址返回 403")
    void create_returns403WhenAddressNotOwned() throws Exception {
        when(orderService.create(any(CreateOrderDTO.class)))
                .thenThrow(new ForbiddenException("无权操作他人的收货地址"));

        mockMvc.perform(
                        post("/api/v1/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(orderDTO())))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("拒绝动词式 URI，/orders/submit 不会触发下单")
    void create_rejectsVerbUri() throws Exception {
        // 405 而非 404：/orders/{id} 这个映射存在，submit 被当成了 id，
        // 而该路径只允许 GET。无论哪个码，关键是下单逻辑不能被触发。
        mockMvc.perform(
                        post("/api/v1/orders/submit")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(orderDTO())))
                .andExpect(status().isMethodNotAllowed());

        verify(orderService, never()).create(any());
    }

    // ---------------- 红包 ----------------

    @Test
    @DisplayName("带券下单成功，响应体含优惠额与应付金额")
    void create_returnsDiscountFields() throws Exception {
        OrderVO vo = orderVO();
        vo.setCouponCode("CODE1");
        vo.setDiscountAmount(new BigDecimal("12.00"));
        vo.setDeliveryFee(new BigDecimal("3.00"));
        vo.setPayableAmount(new BigDecimal("20.70"));
        when(orderService.create(any(CreateOrderDTO.class))).thenReturn(vo);

        mockMvc.perform(
                        post("/api/v1/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"shopId\":7,\"addressId\":30,\"couponCode\":\"CODE1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.couponCode").value("CODE1"))
                .andExpect(jsonPath("$.data.discountAmount").value(12.00))
                .andExpect(jsonPath("$.data.deliveryFee").value(3.00))
                .andExpect(jsonPath("$.data.payableAmount").value(20.70));
    }

    @Test
    @DisplayName("券不可用返回 409，原因透传给前端")
    void create_returns409WhenCouponUnusable() throws Exception {
        when(orderService.create(any(CreateOrderDTO.class)))
                .thenThrow(new BusinessException("还差 20.10 元可用"));

        mockMvc.perform(
                        post("/api/v1/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"shopId\":7,\"addressId\":30,\"couponCode\":\"CODE1\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("还差 20.10 元可用"));
    }

    @Test
    @DisplayName("下单前红包评估返回 200，可用与不可用的都在列表里，金额为元")
    void couponOptions_returns200WithList() throws Exception {
        CouponOptionDTO usable = new CouponOptionDTO();
        usable.setCode("CODE1");
        usable.setTemplateName("满 30 减 12");
        usable.setUsable(true);
        usable.setDiscount(new BigDecimal("12.00"));
        CouponOptionDTO blocked = new CouponOptionDTO();
        blocked.setCode("CODE2");
        blocked.setUsable(false);
        blocked.setDiscount(BigDecimal.ZERO);
        blocked.setReason("还差 8.00 元可用");
        when(orderService.couponOptions(7L)).thenReturn(Arrays.asList(usable, blocked));

        mockMvc.perform(get("/api/v1/orders/coupon-options").param("shopId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].usable").value(true))
                .andExpect(jsonPath("$.data[0].discount").value(12.00))
                .andExpect(jsonPath("$.data[0].templateName").value("满 30 减 12"))
                .andExpect(jsonPath("$.data[1].usable").value(false))
                .andExpect(jsonPath("$.data[1].reason").value("还差 8.00 元可用"))
                .andExpect(jsonPath("$.data[0].coupon").doesNotExist());
    }

    @Test
    @DisplayName("红包评估缺少 shopId 返回 400")
    void couponOptions_returns400WhenNoShopId() throws Exception {
        mockMvc.perform(get("/api/v1/orders/coupon-options")).andExpect(status().isBadRequest());
    }

    // ---------------- 订单列表 ----------------

    @Test
    @DisplayName("订单列表返回 200 与统一分页结构")
    void list_returns200WithPageResult() throws Exception {
        when(orderService.pageByUser(any(OrderQuery.class))).thenReturn(pageResult());

        mockMvc.perform(get("/api/v1/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records").isArray())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(10));
    }

    @Test
    @DisplayName("过滤与分页参数走 Query，并原样透传给 Service")
    void list_passesQueryParams() throws Exception {
        when(orderService.pageByUser(any(OrderQuery.class))).thenReturn(pageResult());

        mockMvc.perform(
                get("/api/v1/orders")
                        .param("status", "2")
                        .param("shopId", "7")
                        .param("page", "2")
                        .param("pageSize", "20"));

        ArgumentCaptor<OrderQuery> captor = ArgumentCaptor.forClass(OrderQuery.class);
        verify(orderService).pageByUser(captor.capture());
        OrderQuery query = captor.getValue();
        Assertions.assertEquals(2, query.getStatus());
        Assertions.assertEquals(7L, query.getShopId());
        Assertions.assertEquals(2, query.getPage());
        Assertions.assertEquals(20, query.getPageSize());
    }

    @Test
    @DisplayName("不传过滤参数时透传 null，由 Service 决定默认值")
    void list_passesNullWhenNoParams() throws Exception {
        when(orderService.pageByUser(any(OrderQuery.class))).thenReturn(pageResult());

        mockMvc.perform(get("/api/v1/orders"));

        ArgumentCaptor<OrderQuery> captor = ArgumentCaptor.forClass(OrderQuery.class);
        verify(orderService).pageByUser(captor.capture());
        Assertions.assertNull(captor.getValue().getStatus());
        Assertions.assertNull(captor.getValue().getShopId());
    }

    @Test
    @DisplayName("分页参数越界返回 400")
    void list_returns400WhenPageSizeOverMax() throws Exception {
        when(orderService.pageByUser(any(OrderQuery.class)))
                .thenThrow(new ParamException("pageSize 必须在 1 到 100 之间"));

        mockMvc.perform(get("/api/v1/orders").param("pageSize", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("用 DELETE 调用集合 URI 返回 405")
    void list_returns405OnDelete() throws Exception {
        mockMvc.perform(delete("/api/v1/orders")).andExpect(status().isMethodNotAllowed());
    }

    // ---------------- 订单详情 ----------------

    @Test
    @DisplayName("CR-9 取消订单：POST /orders/{id}/cancel 返回 200 并把原因传给 Service")
    void cancel_returns200() throws Exception {
        mockMvc.perform(
                        post("/api/v1/orders/60/cancel")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"不想要了\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));

        verify(orderService).cancel(60L, "不想要了");
    }

    @Test
    @DisplayName("CR-9 取消订单：不带请求体也能取消")
    void cancel_acceptsEmptyBody() throws Exception {
        mockMvc.perform(post("/api/v1/orders/60/cancel")).andExpect(status().isOk());

        verify(orderService).cancel(60L, null);
    }

    @Test
    @DisplayName("CR-9 取消订单：状态不允许返回 409")
    void cancel_returns409WhenNotPending() throws Exception {
        org.mockito.Mockito.doThrow(new BusinessException("只有待派送的订单可以取消"))
                .when(orderService)
                .cancel(anyLong(), any());

        mockMvc.perform(post("/api/v1/orders/60/cancel")).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("订单详情返回 200，data 中含明细数组")
    void get_returns200WithDetails() throws Exception {
        when(orderService.getDetail(anyLong())).thenReturn(detailVO());

        mockMvc.perform(get("/api/v1/orders/60"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderNo").value("1234567890"))
                .andExpect(jsonPath("$.data.details").isArray())
                .andExpect(jsonPath("$.data.details[0].itemName").value("宫保鸡丁"));
    }

    @Test
    @DisplayName("订单不存在返回 404")
    void get_returns404WhenMissing() throws Exception {
        when(orderService.getDetail(anyLong())).thenThrow(new NotFoundException("订单不存在"));

        mockMvc.perform(get("/api/v1/orders/60")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("查看他人订单返回 403")
    void get_returns403WhenOtherUser() throws Exception {
        when(orderService.getDetail(anyLong())).thenThrow(new ForbiddenException("无权查看他人的订单"));

        mockMvc.perform(get("/api/v1/orders/60")).andExpect(status().isForbidden());
    }

    // ---------------- 测试夹具 ----------------

    private CreateOrderDTO orderDTO() {
        CreateOrderDTO dto = new CreateOrderDTO();
        dto.setShopId(7L);
        dto.setAddressId(30L);
        dto.setRemark("不要辣");
        return dto;
    }

    private OrderVO orderVO() {
        OrderVO vo = new OrderVO();
        vo.setId(60L);
        vo.setOrderNo("1234567890");
        vo.setShopId(7L);
        vo.setShopName("店铺7");
        vo.setStatus(OrderStatus.PENDING_DISPATCH);
        vo.setAmount(new BigDecimal("29.70"));
        vo.setConsignee("张三");
        return vo;
    }

    private OrderDetailVO detailVO() {
        OrderDetailVO vo = new OrderDetailVO();
        vo.setId(60L);
        vo.setOrderNo("1234567890");
        vo.setShopId(7L);
        vo.setStatus(OrderStatus.PENDING_DISPATCH);
        vo.setAmount(new BigDecimal("29.70"));

        OrderItemVO item = new OrderItemVO();
        item.setItemType(ItemType.DISH);
        item.setDishId(100L);
        item.setItemName("宫保鸡丁");
        item.setUnitPrice(new BigDecimal("9.90"));
        item.setQuantity(3);
        item.setAmount(new BigDecimal("29.70"));
        vo.setDetails(Collections.singletonList(item));
        return vo;
    }

    private PageResult<OrderVO> pageResult() {
        return new PageResult<>(Collections.singletonList(orderVO()), 1L, 1, 10);
    }
}
