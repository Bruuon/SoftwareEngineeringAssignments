package elm.shop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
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

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.auth.IdentityHeaders;
import elm.common.exception.ParamException;
import elm.shop.dto.CreateProductDTO;
import elm.shop.dto.ProductResponseDTO;
import elm.shop.dto.UpdateProductDTO;
import elm.shop.service.DishService;
import elm.shop.service.ShopOwnership;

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

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@WebMvcTest(ProductController.class)
@AutoConfigureMockMvc
@DisplayName("商品模块 Controller 测试")
class ProductControllerTest {

    private final MockMvc mockMvc;

    private final ObjectMapper objectMapper;

    @MockBean private DishService dishService;

    @MockBean private ShopOwnership ownership;

    @Autowired
    ProductControllerTest(MockMvc mockMvc, ObjectMapper objectMapper) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
    }

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    @Test
    @DisplayName("商品分页列表查询成功并传递分页参数")
    void listProducts_success_passesQueryParams() throws Exception {
        ProductResponseDTO product = productResponse();
        PageResult<ProductResponseDTO> pageResult =
                new PageResult<>(Collections.singletonList(product), 1L, 2, 5);

        when(dishService.listProducts(eq(10L), eq(20L), any(PageQuery.class), anyBoolean()))
                .thenReturn(pageResult);

        mockMvc.perform(
                        get("/api/v1/shops/10/products")
                                .param("categoryId", "20")
                                .param("page", "2")
                                .param("pageSize", "5")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, UserRole.CUSTOMER.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(100))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.pageSize").value(5));

        ArgumentCaptor<PageQuery> pageQueryCaptor = ArgumentCaptor.forClass(PageQuery.class);
        verify(dishService).listProducts(eq(10L), eq(20L), pageQueryCaptor.capture(), eq(false));
        assertEquals(Integer.valueOf(2), pageQueryCaptor.getValue().getPage());
        assertEquals(Integer.valueOf(5), pageQueryCaptor.getValue().getPageSize());
    }

    @Test
    @DisplayName("商家访问自己店铺商品列表时 includeAllStatus 为 true")
    void listProducts_merchantOwner_includeAllStatus() throws Exception {
        when(ownership.ownsShop(88L, 10L)).thenReturn(true);

        PageResult<ProductResponseDTO> empty = new PageResult<>(Collections.emptyList(), 0L, 1, 10);

        when(dishService.listProducts(eq(10L), any(), any(PageQuery.class), eq(true)))
                .thenReturn(empty);

        mockMvc.perform(
                        get("/api/v1/shops/10/products")
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));

        verify(dishService).listProducts(eq(10L), any(), any(PageQuery.class), eq(true));
    }

    @Test
    @DisplayName("商家访问别人店铺的商品列表时降级为顾客视角，只看起售")
    void listProducts_merchantNotOwner_fallsBackToCustomerView() throws Exception {
        when(ownership.ownsShop(88L, 10L)).thenReturn(false);

        PageResult<ProductResponseDTO> empty = new PageResult<>(Collections.emptyList(), 0L, 1, 10);

        when(dishService.listProducts(eq(10L), any(), any(PageQuery.class), eq(false)))
                .thenReturn(empty);

        mockMvc.perform(
                        get("/api/v1/shops/10/products")
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));

        verify(dishService).listProducts(eq(10L), any(), any(PageQuery.class), eq(false));
    }

    @Test
    @DisplayName("商品详情查询成功返回 200")
    void getProduct_success_returns200() throws Exception {
        when(dishService.getProduct(100L)).thenReturn(productResponse());

        mockMvc.perform(
                        get("/api/v1/products/100")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, UserRole.CUSTOMER.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.id").value(100))
                .andExpect(jsonPath("$.data.name").value("宫保鸡丁"));

        verify(dishService).getProduct(100L);
    }

    @Test
    @DisplayName("商家新增商品成功返回 201 并使用登录商家ID")
    void createProduct_success_returns201AndUsesLoginMerchantId() throws Exception {

        when(dishService.createProduct(eq(88L), eq(10L), any())).thenReturn(productResponse());

        Map<String, Object> body = productBody();
        body.put("merchantId", 999L);
        body.put("shopId", 999L);

        mockMvc.perform(
                        post("/api/v1/merchant/shops/10/products")
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.id").value(100));

        ArgumentCaptor<CreateProductDTO> dtoCaptor =
                ArgumentCaptor.forClass(CreateProductDTO.class);
        verify(dishService).createProduct(eq(88L), eq(10L), dtoCaptor.capture());
        assertEquals(Long.valueOf(20L), dtoCaptor.getValue().getCategoryId());
        assertEquals("宫保鸡丁", dtoCaptor.getValue().getName());
    }

    @Test
    @DisplayName("商家修改商品成功返回 200 并使用登录商家ID")
    void updateProduct_success_returns200AndUsesLoginMerchantId() throws Exception {

        when(dishService.updateProduct(eq(88L), eq(100L), any())).thenReturn(productResponse());

        Map<String, Object> body = new HashMap<>();
        body.put("name", "新名称");
        body.put("merchantId", 999L);

        mockMvc.perform(
                        patch("/api/v1/merchant/products/100")
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.id").value(100));

        ArgumentCaptor<UpdateProductDTO> dtoCaptor =
                ArgumentCaptor.forClass(UpdateProductDTO.class);
        verify(dishService).updateProduct(eq(88L), eq(100L), dtoCaptor.capture());
        assertEquals("新名称", dtoCaptor.getValue().getName());
    }

    @Test
    @DisplayName("未登录访问商家新增商品返回 401")
    void createProduct_withoutLogin_returns401() throws Exception {
        mockMvc.perform(
                        post("/api/v1/merchant/shops/10/products")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(productBody())))
                .andExpect(status().isUnauthorized());

        verify(dishService, never()).createProduct(any(), any(), any());
    }

    @Test
    @DisplayName("非商家角色访问修改商品返回 403")
    void updateProduct_withCustomerRole_returns403() throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("name", "新名称");

        mockMvc.perform(
                        patch("/api/v1/merchant/products/100")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, UserRole.CUSTOMER.name())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("仅商家可操作"));

        verify(dishService, never()).updateProduct(any(), any(), any());
    }

    @Test
    @DisplayName("Service 抛参数异常时商品详情返回 400")
    void getProduct_whenServiceThrowsParamException_returns400() throws Exception {

        when(dishService.getProduct(100L)).thenThrow(new ParamException("商品ID不能为空"));

        mockMvc.perform(
                        get("/api/v1/products/100")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, UserRole.CUSTOMER.name()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("商品ID不能为空"));
    }

    private ProductResponseDTO productResponse() {
        ProductResponseDTO response = new ProductResponseDTO();
        response.setId(100L);
        response.setCategoryId(20L);
        response.setName("宫保鸡丁");
        response.setPrice(new BigDecimal("28.00"));
        response.setStock(100);
        response.setStatus(1);
        response.setFlavors(Collections.emptyList());
        return response;
    }

    private Map<String, Object> productBody() {
        Map<String, Object> body = new HashMap<>();
        body.put("categoryId", 20L);
        body.put("name", "宫保鸡丁");
        body.put("price", new BigDecimal("28.00"));
        body.put("stock", 100);
        body.put("status", 1);
        body.put("flavors", Collections.emptyList());
        return body;
    }

    @Test
    @DisplayName("商家删除菜品成功返回 200")
    void deleteProduct_success_returns200() throws Exception {
        doNothing().when(dishService).deleteProduct(88L, 100L);

        mockMvc.perform(
                        delete("/api/v1/merchant/products/100")
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("删除成功"));

        verify(dishService).deleteProduct(88L, 100L);
    }

    @Test
    @DisplayName("非商家删除菜品返回 403")
    void deleteProduct_withCustomerRole_returns403() throws Exception {
        mockMvc.perform(
                        delete("/api/v1/merchant/products/100")
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, UserRole.CUSTOMER.name()))
                .andExpect(status().isForbidden());

        verify(dishService, never()).deleteProduct(any(), any());
    }
}
