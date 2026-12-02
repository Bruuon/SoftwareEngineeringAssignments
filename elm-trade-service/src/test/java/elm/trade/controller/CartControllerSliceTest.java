package elm.trade.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.ItemType;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.trade.dto.AddCartItemDTO;
import elm.trade.dto.UpdateCartItemDTO;
import elm.trade.service.CartService;
import elm.trade.vo.CartItemVO;
import elm.trade.vo.CartShopGroupVO;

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
 * 购物车接口的切片测试。只加载 Web 层，CartService 被 @MockBean 隔离， 断言的是「HTTP 契约」：URI 形状、方法语义、状态码、响应体结构。 业务分支已在
 * CartServiceImplTest 覆盖，这里不重复。
 *
 * <p>addFilters = false：登录校验属于过滤器的职责，已由 LoginCheckFilterTest 单独覆盖， 在每个 Controller 切片里重测一遍 401
 * 是重复劳动，也会把切片的关注点搅浑。
 */
@WebMvcTest(CartController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("购物车接口 CartController")
class CartControllerSliceTest {

    private final MockMvc mockMvc;

    private final ObjectMapper objectMapper;

    @Autowired
    CartControllerSliceTest(MockMvc mockMvc, ObjectMapper objectMapper) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
    }

    @MockBean private CartService cartService;

    // ---------------- 加入购物车 ----------------

    @Test
    @DisplayName("加入购物车成功返回 201 与条目信息")
    void addItem_returns201WithItem() throws Exception {
        when(cartService.addItem(any(AddCartItemDTO.class))).thenReturn(itemVO());

        mockMvc.perform(
                        post("/api/v1/cart-items")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dishDTO())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.quantity").value(1))
                .andExpect(jsonPath("$.data.itemName").value("宫保鸡丁"));
    }

    @Test
    @DisplayName("响应体固定为 code、msg、data 三个字段")
    void addItem_returnsThreeFieldBody() throws Exception {
        when(cartService.addItem(any(AddCartItemDTO.class))).thenReturn(itemVO());

        mockMvc.perform(
                        post("/api/v1/cart-items")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dishDTO())))
                .andExpect(jsonPath("$.code").exists())
                .andExpect(jsonPath("$.msg").exists())
                .andExpect(jsonPath("$.data").exists());
    }

    @Test
    @DisplayName("商品标识缺失返回 400")
    void addItem_returns400WhenNoItemId() throws Exception {
        when(cartService.addItem(any(AddCartItemDTO.class)))
                .thenThrow(new ParamException("dishId 与 setmealId 必须提供其一"));

        mockMvc.perform(
                        post("/api/v1/cart-items")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"itemType\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    @DisplayName("商品不存在返回 404")
    void addItem_returns404WhenDishMissing() throws Exception {
        when(cartService.addItem(any(AddCartItemDTO.class)))
                .thenThrow(new NotFoundException("菜品不存在或已下架"));

        mockMvc.perform(
                        post("/api/v1/cart-items")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dishDTO())))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("库存不足返回 409")
    void addItem_returns409WhenOutOfStock() throws Exception {
        when(cartService.addItem(any(AddCartItemDTO.class)))
                .thenThrow(new BusinessException("库存不足"));

        mockMvc.perform(
                        post("/api/v1/cart-items")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dishDTO())))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("店铺打烊返回 409")
    void addItem_returns409WhenShopClosed() throws Exception {
        when(cartService.addItem(any(AddCartItemDTO.class)))
                .thenThrow(new BusinessException("店铺当前不营业"));

        mockMvc.perform(
                        post("/api/v1/cart-items")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dishDTO())))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("请求体原样透传给 Service，不在 Controller 里改写")
    void addItem_passesDtoThrough() throws Exception {
        when(cartService.addItem(any(AddCartItemDTO.class))).thenReturn(itemVO());

        mockMvc.perform(
                post("/api/v1/cart-items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dishDTO())));

        ArgumentCaptor<AddCartItemDTO> captor = ArgumentCaptor.forClass(AddCartItemDTO.class);
        verify(cartService).addItem(captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals(100L, captor.getValue().getProductId());
    }

    // ---------------- 查看购物车 ----------------

    @Test
    @DisplayName("查看购物车返回 200 与按店铺分组的结构")
    void list_returns200WithGroups() throws Exception {
        when(cartService.listGrouped()).thenReturn(Arrays.asList(shopGroup(7L), shopGroup(8L)));

        mockMvc.perform(get("/api/v1/cart-items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].shopId").value(7))
                .andExpect(jsonPath("$.data[0].items").isArray());
    }

    @Test
    @DisplayName("购物车为空时 data 是空数组而不是 null")
    void list_returnsEmptyArrayNotNull() throws Exception {
        when(cartService.listGrouped()).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/v1/cart-items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    @DisplayName("用 PUT 调用集合 URI 返回 405")
    void list_returns405OnPut() throws Exception {
        mockMvc.perform(put("/api/v1/cart-items")).andExpect(status().isMethodNotAllowed());
    }

    // ---------------- 修改数量 ----------------

    @Test
    @DisplayName("修改数量返回 200，并把 id 与数量透传给 Service")
    void updateQuantity_returns200() throws Exception {
        doNothing().when(cartService).updateQuantity(anyLong(), any());

        mockMvc.perform(
                        patch("/api/v1/cart-items/50")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(quantityDTO(3))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));

        verify(cartService).updateQuantity(eq(50L), eq(3));
    }

    @Test
    @DisplayName("数量非法返回 400")
    void updateQuantity_returns400WhenInvalid() throws Exception {
        doThrow(new ParamException("数量不能为负")).when(cartService).updateQuantity(anyLong(), any());

        mockMvc.perform(
                        patch("/api/v1/cart-items/50")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(quantityDTO(-1))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("修改他人条目返回 403")
    void updateQuantity_returns403WhenOtherUser() throws Exception {
        doThrow(new ForbiddenException("无权操作他人的购物车"))
                .when(cartService)
                .updateQuantity(anyLong(), any());

        mockMvc.perform(
                        patch("/api/v1/cart-items/50")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(quantityDTO(2))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("条目不存在返回 404")
    void updateQuantity_returns404WhenMissing() throws Exception {
        doThrow(new NotFoundException("购物车条目不存在"))
                .when(cartService)
                .updateQuantity(anyLong(), any());

        mockMvc.perform(
                        patch("/api/v1/cart-items/50")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(quantityDTO(2))))
                .andExpect(status().isNotFound());
    }

    // ---------------- 删除与清空 ----------------

    @Test
    @DisplayName("删除单个条目返回 204 且响应体为空")
    void removeItem_returns204() throws Exception {
        doNothing().when(cartService).removeItem(anyLong());

        mockMvc.perform(delete("/api/v1/cart-items/50"))
                .andExpect(status().isNoContent())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                                .string(""));

        verify(cartService).removeItem(50L);
    }

    @Test
    @DisplayName("删除不存在的条目返回 404")
    void removeItem_returns404WhenMissing() throws Exception {
        doThrow(new NotFoundException("购物车条目不存在")).when(cartService).removeItem(anyLong());

        mockMvc.perform(delete("/api/v1/cart-items/50")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("清空购物车返回 204")
    void clear_returns204() throws Exception {
        doNothing().when(cartService).clear(any());

        mockMvc.perform(delete("/api/v1/cart-items")).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("不传 shopId 时传给 Service 的是 null，表示清空全车")
    void clear_passesNullWhenNoShopId() throws Exception {
        doNothing().when(cartService).clear(any());

        mockMvc.perform(delete("/api/v1/cart-items"));

        verify(cartService).clear(null);
    }

    @Test
    @DisplayName("shopId 走 Query 参数并透传给 Service")
    void clear_passesShopId() throws Exception {
        doNothing().when(cartService).clear(any());

        mockMvc.perform(delete("/api/v1/cart-items").param("shopId", "7"))
                .andExpect(status().isNoContent());

        verify(cartService).clear(7L);
    }

    @Test
    @DisplayName("拒绝动词式 URI，/cart-items/clean 不会触发清空")
    void clear_rejectsVerbUri() throws Exception {
        // /cart-items/{id} 映射存在，clean 被当成 id 转 Long 失败 → 400；关键是清空逻辑不能被触发
        mockMvc.perform(delete("/api/v1/cart-items/clean")).andExpect(status().isBadRequest());

        verify(cartService, never()).clear(any());
    }

    // ---------------- 测试夹具 ----------------

    private AddCartItemDTO dishDTO() {
        AddCartItemDTO dto = new AddCartItemDTO();
        dto.setItemType(ItemType.DISH);
        dto.setProductId(100L);
        dto.setQuantity(1);
        return dto;
    }

    private UpdateCartItemDTO quantityDTO(int quantity) {
        UpdateCartItemDTO dto = new UpdateCartItemDTO();
        dto.setQuantity(quantity);
        return dto;
    }

    private CartItemVO itemVO() {
        CartItemVO vo = new CartItemVO();
        vo.setId(50L);
        vo.setItemType(ItemType.DISH);
        vo.setProductId(100L);
        vo.setItemName("宫保鸡丁");
        vo.setUnitPrice(new BigDecimal("9.90"));
        vo.setQuantity(1);
        vo.setAmount(new BigDecimal("9.90"));
        vo.setAvailable(true);
        return vo;
    }

    private CartShopGroupVO shopGroup(long shopId) {
        CartShopGroupVO group = new CartShopGroupVO();
        group.setShopId(shopId);
        group.setShopName("店铺" + shopId);
        group.setOrderable(true);
        group.setTotalAmount(new BigDecimal("9.90"));
        group.setItems(Collections.singletonList(itemVO()));
        return group;
    }
}
