package elm.shop.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.shop.dto.ShopCreateDTO;
import elm.shop.dto.ShopResponseDTO;
import elm.shop.dto.ShopUpdateDTO;
import elm.shop.service.ShopService;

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
import java.util.Arrays;

/** 商家店铺管理接口切片测试。角色判断在 Controller，用 UserContext 直接给身份 */
@WebMvcTest(ShopController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("商家店铺接口 ShopController")
class ShopControllerSliceTest {

    private final MockMvc mockMvc;

    private final ObjectMapper objectMapper;

    @MockBean private ShopService shopService;

    @Autowired
    ShopControllerSliceTest(MockMvc mockMvc, ObjectMapper objectMapper) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
    }

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    // ==================== 创建店铺 ====================

    @Test
    @DisplayName("商家创建店铺返回 201 与新店铺 ID")
    void createShop_returns201WithShopId() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        when(shopService.createShop(any(ShopCreateDTO.class), eq(5L))).thenReturn(88L);

        mockMvc.perform(
                        post("/api/v1/merchant/shops")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(createDTO())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data").value(88));

        verify(shopService).createShop(any(ShopCreateDTO.class), eq(5L));
    }

    @Test
    @DisplayName("创建店铺：未登录返回 403")
    void createShop_returns403WhenAnonymous() throws Exception {
        mockMvc.perform(
                        post("/api/v1/merchant/shops")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(createDTO())))
                .andExpect(status().isForbidden());

        verify(shopService, never()).createShop(any(), anyLong());
    }

    @Test
    @DisplayName("创建店铺：顾客身份返回 403")
    void createShop_returns403WhenCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));

        mockMvc.perform(
                        post("/api/v1/merchant/shops")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(createDTO())))
                .andExpect(status().isForbidden());

        verify(shopService, never()).createShop(any(), anyLong());
    }

    // ==================== 修改店铺 ====================

    @Test
    @DisplayName("商家修改店铺返回 200 并带上当前商家 ID")
    void updateShop_returns200() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        doNothing().when(shopService).updateShop(any(ShopUpdateDTO.class), eq(7L), eq(5L));

        ShopUpdateDTO dto = new ShopUpdateDTO();
        dto.setShopName("改名后的店");

        mockMvc.perform(
                        patch("/api/v1/merchant/shops/7")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.msg").value("修改成功"));

        verify(shopService).updateShop(any(ShopUpdateDTO.class), eq(7L), eq(5L));
    }

    @Test
    @DisplayName("修改店铺：顾客身份返回 403")
    void updateShop_returns403WhenCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));

        mockMvc.perform(
                        patch("/api/v1/merchant/shops/7")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());

        verify(shopService, never()).updateShop(any(), anyLong(), anyLong());
    }

    // ==================== 店铺列表 ====================

    @Test
    @DisplayName("商家店铺列表只返回自己的店")
    void getShopList_returnsOwnShops() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        when(shopService.getShopList(5L))
                .thenReturn(Arrays.asList(response(1L, "一号店"), response(2L, "二号店")));

        mockMvc.perform(get("/api/v1/merchant/shops"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].shopName").value("一号店"));

        verify(shopService).getShopList(5L);
    }

    @Test
    @DisplayName("店铺列表：未登录返回 403")
    void getShopList_returns403WhenAnonymous() throws Exception {
        mockMvc.perform(get("/api/v1/merchant/shops")).andExpect(status().isForbidden());

        verify(shopService, never()).getShopList(anyLong());
    }

    // ==================== 临时闭店 / 恢复营业 ====================

    @Test
    @DisplayName("临时闭店返回 200")
    void closeShop_returns200() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        doNothing().when(shopService).closeShop(7L, 5L);

        mockMvc.perform(post("/api/v1/merchant/shops/7/close"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.msg").value("已临时闭店"));

        verify(shopService).closeShop(7L, 5L);
    }

    @Test
    @DisplayName("临时闭店：未登录返回 403")
    void closeShop_returns403WhenAnonymous() throws Exception {
        mockMvc.perform(post("/api/v1/merchant/shops/7/close")).andExpect(status().isForbidden());

        verify(shopService, never()).closeShop(anyLong(), anyLong());
    }

    @Test
    @DisplayName("恢复营业返回 200")
    void openShop_returns200() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));
        doNothing().when(shopService).openShop(7L, 5L);

        mockMvc.perform(post("/api/v1/merchant/shops/7/open"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.msg").value("店铺已营业"));

        verify(shopService).openShop(7L, 5L);
    }

    @Test
    @DisplayName("恢复营业：顾客身份返回 403")
    void openShop_returns403WhenCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));

        mockMvc.perform(post("/api/v1/merchant/shops/7/open")).andExpect(status().isForbidden());

        verify(shopService, never()).openShop(anyLong(), anyLong());
    }

    @Test
    @DisplayName("修改店铺：未登录返回 403")
    void updateShop_returns403WhenAnonymous() throws Exception {
        mockMvc.perform(
                        patch("/api/v1/merchant/shops/7")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());

        verify(shopService, never()).updateShop(any(), anyLong(), anyLong());
    }

    @Test
    @DisplayName("店铺列表：顾客身份返回 403")
    void getShopList_returns403WhenCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));

        mockMvc.perform(get("/api/v1/merchant/shops")).andExpect(status().isForbidden());

        verify(shopService, never()).getShopList(anyLong());
    }

    @Test
    @DisplayName("临时闭店：顾客身份返回 403")
    void closeShop_returns403WhenCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));

        mockMvc.perform(post("/api/v1/merchant/shops/7/close")).andExpect(status().isForbidden());

        verify(shopService, never()).closeShop(anyLong(), anyLong());
    }

    @Test
    @DisplayName("恢复营业：未登录返回 403")
    void openShop_returns403WhenAnonymous() throws Exception {
        mockMvc.perform(post("/api/v1/merchant/shops/7/open")).andExpect(status().isForbidden());

        verify(shopService, never()).openShop(anyLong(), anyLong());
    }

    private ShopCreateDTO createDTO() {
        ShopCreateDTO dto = new ShopCreateDTO();
        dto.setShopName("测试小馆");
        dto.setAddress("软件园一期");
        dto.setPhone("13800138000");
        return dto;
    }

    private ShopResponseDTO response(Long id, String name) {
        ShopResponseDTO dto = new ShopResponseDTO();
        dto.setId(id);
        dto.setMerchantId(5L);
        dto.setShopName(name);
        dto.setAuditStatus(1);
        dto.setBusinessStatus(1);
        dto.setPlatformStatus(1);
        dto.setMinOrderAmount(new BigDecimal("20.00"));
        dto.setDeliveryFee(new BigDecimal("3.00"));
        return dto;
    }
}
