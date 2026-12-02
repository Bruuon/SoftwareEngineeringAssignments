package elm.shop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.auth.IdentityHeaders;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.ParamException;
import elm.shop.dto.CategoryResponseDTO;
import elm.shop.service.CategoryService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@WebMvcTest(CategoryController.class)
@AutoConfigureMockMvc
@DisplayName("分类模块 Controller 测试")
class CategoryControllerTest {

    private final MockMvc mockMvc;

    private final ObjectMapper objectMapper;

    @MockBean private CategoryService categoryService;

    @Autowired
    CategoryControllerTest(MockMvc mockMvc, ObjectMapper objectMapper) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
    }

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    @Test
    @DisplayName("店铺分类列表查询成功返回 200")
    void listByShopId_success_returns200() throws Exception {
        CategoryResponseDTO category = new CategoryResponseDTO();
        category.setId(1L);
        category.setType(1);
        category.setName("热销");
        category.setSort(0);

        when(categoryService.listByShopId(10L, 1)).thenReturn(Collections.singletonList(category));

        mockMvc.perform(
                        get("/api/v1/shops/10/categories")
                                .param("type", "1")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, UserRole.CUSTOMER.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].name").value("热销"));

        verify(categoryService).listByShopId(10L, 1);
    }

    @Test
    @DisplayName("商家新增分类成功返回 201")
    void create_success_returns201AndUsesLoginMerchantId() throws Exception {
        CategoryResponseDTO response = new CategoryResponseDTO();
        response.setId(100L);
        response.setType(1);
        response.setName("热销");
        response.setSort(0);

        when(categoryService.create(eq(88L), eq(10L), any())).thenReturn(response);

        Map<String, Object> body = new HashMap<>();
        body.put("type", 1);
        body.put("name", "热销");
        body.put("sort", 0);
        body.put("merchantId", 999L);

        mockMvc.perform(
                        post("/api/v1/merchant/shops/10/categories")
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.id").value(100))
                .andExpect(jsonPath("$.data.name").value("热销"));

        ArgumentCaptor<elm.shop.dto.CreateCategoryDTO> dtoCaptor =
                ArgumentCaptor.forClass(elm.shop.dto.CreateCategoryDTO.class);
        verify(categoryService).create(eq(88L), eq(10L), dtoCaptor.capture());
        assertEquals("热销", dtoCaptor.getValue().getName());
    }

    @Test
    @DisplayName("未登录访问商家新增分类返回 401")
    void create_withoutLogin_returns401() throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("type", 1);
        body.put("name", "热销");

        mockMvc.perform(
                        post("/api/v1/merchant/shops/10/categories")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isUnauthorized());

        verify(categoryService, never()).create(any(), any(), any());
    }

    @Test
    @DisplayName("非商家角色访问新增分类返回 403")
    void create_withCustomerRole_returns403() throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("type", 1);
        body.put("name", "热销");

        mockMvc.perform(
                        post("/api/v1/merchant/shops/10/categories")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, UserRole.CUSTOMER.name())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("仅商家可操作"));

        verify(categoryService, never()).create(any(), any(), any());
    }

    @Test
    @DisplayName("Service 抛参数异常时返回 400")
    void listByShopId_whenServiceThrowsParamException_returns400() throws Exception {

        when(categoryService.listByShopId(10L, 3)).thenThrow(new ParamException("分类类型只能为1或2"));

        mockMvc.perform(
                        get("/api/v1/shops/10/categories")
                                .param("type", "3")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, UserRole.CUSTOMER.name()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("分类类型只能为1或2"));
    }

    // ==================== 修改分类 ====================

    @Test
    @DisplayName("商家修改分类成功返回 200")
    void update_success_returns200() throws Exception {
        CategoryResponseDTO response = new CategoryResponseDTO();
        response.setId(100L);
        response.setType(1);
        response.setName("招牌菜");
        response.setSort(2);

        when(categoryService.updateCategory(eq(88L), eq(10L), eq(100L), any()))
                .thenReturn(response);

        Map<String, Object> body = new HashMap<>();
        body.put("name", "招牌菜");
        body.put("sort", 2);

        mockMvc.perform(
                        patch("/api/v1/merchant/shops/10/categories/100")
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("招牌菜"))
                .andExpect(jsonPath("$.data.sort").value(2));

        ArgumentCaptor<elm.shop.dto.UpdateCategoryDTO> dtoCaptor =
                ArgumentCaptor.forClass(elm.shop.dto.UpdateCategoryDTO.class);
        verify(categoryService).updateCategory(eq(88L), eq(10L), eq(100L), dtoCaptor.capture());
        assertEquals("招牌菜", dtoCaptor.getValue().getName());
    }

    @Test
    @DisplayName("非商家角色修改分类返回 403")
    void update_withCustomerRole_returns403() throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("name", "招牌菜");

        mockMvc.perform(
                        patch("/api/v1/merchant/shops/10/categories/100")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, UserRole.CUSTOMER.name())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.msg").value("仅商家可操作"));

        verify(categoryService, never()).updateCategory(any(), any(), any(), any());
    }

    @Test
    @DisplayName("修改不属于自己的分类返回 403")
    void update_whenNotOwner_returns403() throws Exception {
        when(categoryService.updateCategory(eq(88L), eq(10L), eq(100L), any()))
                .thenThrow(new ForbiddenException("无权操作该店铺"));

        Map<String, Object> body = new HashMap<>();
        body.put("name", "招牌菜");

        mockMvc.perform(
                        patch("/api/v1/merchant/shops/10/categories/100")
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden());
    }

    // ==================== 删除分类 ====================

    @Test
    @DisplayName("商家删除分类成功返回 200")
    void delete_success_returns200() throws Exception {
        doNothing().when(categoryService).deleteCategory(88L, 10L, 100L);

        mockMvc.perform(
                        delete("/api/v1/merchant/shops/10/categories/100")
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.msg").value("删除成功"));

        verify(categoryService).deleteCategory(88L, 10L, 100L);
    }

    @Test
    @DisplayName("非商家角色删除分类返回 403")
    void delete_withCustomerRole_returns403() throws Exception {
        mockMvc.perform(
                        delete("/api/v1/merchant/shops/10/categories/100")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, UserRole.CUSTOMER.name()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.msg").value("仅商家可操作"));

        verify(categoryService, never()).deleteCategory(any(), any(), any());
    }

    @Test
    @DisplayName("删除分类下仍有商品时返回 409")
    void delete_whenCategoryNotEmpty_returns409() throws Exception {
        doThrow(new BusinessException("分类下还有商品，不能删除"))
                .when(categoryService)
                .deleteCategory(88L, 10L, 100L);

        mockMvc.perform(
                        delete("/api/v1/merchant/shops/10/categories/100")
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("分类下还有商品，不能删除"));
    }
}
