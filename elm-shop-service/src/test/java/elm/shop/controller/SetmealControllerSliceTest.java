package elm.shop.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.LoginUser;
import elm.common.PageResult;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.shop.dto.CreateSetmealDTO;
import elm.shop.dto.SetmealResponseDTO;
import elm.shop.dto.UpdateSetmealDTO;
import elm.shop.service.SetmealService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Collections;

/** 套餐接口切片测试。角色判断在 Controller，用 UserContext 直接给身份 */
@WebMvcTest(SetmealController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("套餐接口 SetmealController")
class SetmealControllerSliceTest {

    private final MockMvc mockMvc;

    private final ObjectMapper objectMapper;

    @MockBean private SetmealService setmealService;

    @Autowired
    SetmealControllerSliceTest(MockMvc mockMvc, ObjectMapper objectMapper) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
    }

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    @Test
    @DisplayName("顾客看列表：只要上架的")
    void list_customerGetsOnSale() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));
        when(setmealService.listSetmeals(eq(7L), eq(false), any(), any()))
                .thenReturn(new PageResult<>(Collections.singletonList(response()), 1L, 1, 10));

        mockMvc.perform(get("/api/v1/shops/7/setmeals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].name").value("双人餐"));

        verify(setmealService).listSetmeals(eq(7L), eq(false), any(), any());
    }

    @Test
    @DisplayName("商家看列表：含下架的")
    void list_merchantGetsAll() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        when(setmealService.listSetmeals(eq(7L), eq(true), any(), any()))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L, 1, 10));

        mockMvc.perform(get("/api/v1/shops/7/setmeals")).andExpect(status().isOk());

        verify(setmealService).listSetmeals(eq(7L), eq(true), any(), any());
    }

    @Test
    @DisplayName("详情返回 200 含菜品数组")
    void get_returns200WithDishes() throws Exception {
        when(setmealService.getSetmeal(200L)).thenReturn(response());

        mockMvc.perform(get("/api/v1/setmeals/200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dishes").isArray())
                .andExpect(jsonPath("$.data.dishes[0].dishName").value("宫保鸡丁"));
    }

    @Test
    @DisplayName("详情不存在 404")
    void get_returns404() throws Exception {
        when(setmealService.getSetmeal(anyLong())).thenThrow(new NotFoundException("套餐不存在"));

        mockMvc.perform(get("/api/v1/setmeals/999")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("商家新建返回 201，商家 id 取自登录态")
    void create_returns201() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        when(setmealService.createSetmeal(eq(5L), eq(7L), any(CreateSetmealDTO.class)))
                .thenReturn(response());

        mockMvc.perform(
                        post("/api/v1/merchant/shops/7/setmeals")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new CreateSetmealDTO())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(200));
    }

    @Test
    @DisplayName("顾客调商家接口 403，Service 零调用")
    void create_returns403ForCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));

        mockMvc.perform(
                        post("/api/v1/merchant/shops/7/setmeals")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());

        verify(setmealService, never()).createSetmeal(any(), any(), any());
    }

    @Test
    @DisplayName("名称重复 409")
    void create_returns409OnDuplicate() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        when(setmealService.createSetmeal(anyLong(), anyLong(), any()))
                .thenThrow(new DuplicateException("套餐名称已存在"));

        mockMvc.perform(
                        post("/api/v1/merchant/shops/7/setmeals")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("修改返回 200，id 与请求体透传")
    void update_returns200() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        when(setmealService.updateSetmeal(eq(5L), eq(200L), any(UpdateSetmealDTO.class)))
                .thenReturn(response());

        mockMvc.perform(
                        patch("/api/v1/merchant/setmeals/200")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));
    }

    @Test
    @DisplayName("改别家店的套餐 403")
    void update_returns403ForOtherShop() throws Exception {
        UserContext.setCurrentUser(new LoginUser(6L, UserRole.MERCHANT));
        when(setmealService.updateSetmeal(anyLong(), anyLong(), any()))
                .thenThrow(new ForbiddenException("无权操作该店铺"));

        mockMvc.perform(
                        patch("/api/v1/merchant/setmeals/200")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("删除返回 204 且响应体为空")
    void delete_returns204() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        doNothing().when(setmealService).deleteSetmeal(5L, 200L);

        mockMvc.perform(delete("/api/v1/merchant/setmeals/200")).andExpect(status().isNoContent());

        verify(setmealService).deleteSetmeal(5L, 200L);
    }

    @Test
    @DisplayName("顾客不能删套餐")
    void delete_returns403ForCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));

        mockMvc.perform(delete("/api/v1/merchant/setmeals/200")).andExpect(status().isForbidden());

        verify(setmealService, never()).deleteSetmeal(any(), any());
    }

    @Test
    @DisplayName("游客看列表：按顾客视角只要上架的")
    void list_anonymousGetsOnSale() throws Exception {
        when(setmealService.listSetmeals(eq(7L), eq(false), any(), any()))
                .thenReturn(new PageResult<>(Collections.singletonList(response()), 1L, 1, 10));

        mockMvc.perform(get("/api/v1/shops/7/setmeals")).andExpect(status().isOk());

        verify(setmealService).listSetmeals(eq(7L), eq(false), any(), any());
    }

    @Test
    @DisplayName("新增套餐：未登录返回 403")
    void create_returns403WhenAnonymous() throws Exception {
        mockMvc.perform(
                        post("/api/v1/merchant/shops/7/setmeals")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());

        verify(setmealService, never()).createSetmeal(anyLong(), anyLong(), any());
    }

    private SetmealResponseDTO response() {
        SetmealResponseDTO dto = new SetmealResponseDTO();
        dto.setId(200L);
        dto.setShopId(7L);
        dto.setName("双人餐");
        dto.setPrice(new BigDecimal("39.00"));
        dto.setStatus(1);
        SetmealResponseDTO.Item item = new SetmealResponseDTO.Item();
        item.setDishId(100L);
        item.setDishName("宫保鸡丁");
        item.setDishPrice(new BigDecimal("9.90"));
        item.setCopies(1);
        dto.setDishes(Collections.singletonList(item));
        return dto;
    }
}
