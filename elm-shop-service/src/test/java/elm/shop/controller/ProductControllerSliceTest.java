package elm.shop.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.UserContext;
import elm.shop.dto.ProductResponseDTO;
import elm.shop.service.DishService;
import elm.shop.service.ShopOwnership;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;

/**
 * 商品接口的游客与兜底分支测试。
 *
 * `ProductControllerTest` 走全链路，未登录请求被过滤器拦在门外，
 * 所以"上下文没有登录用户"这一侧分支打不到。这里关掉过滤器：
 * 商品列表对游客开放，应当降级为只看起售；写接口则必须拒绝。
 */
@WebMvcTest(ProductController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("商品接口游客与兜底分支 ProductController")
class ProductControllerSliceTest {

    private final MockMvc mockMvc;

    @MockBean private DishService dishService;

    @MockBean private ShopOwnership ownership;

    @Autowired
    ProductControllerSliceTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    @Test
    @DisplayName("游客查商品列表：按顾客视角只看起售，不做归属校验")
    void listProducts_anonymousSeesOnSaleOnly() throws Exception {
        when(dishService.listProducts(eq(10L), any(), any(PageQuery.class), eq(false)))
                .thenReturn(new PageResult<ProductResponseDTO>(Collections.emptyList(), 0L, 1, 10));

        mockMvc.perform(get("/api/v1/shops/10/products")).andExpect(status().isOk());

        verify(dishService).listProducts(eq(10L), any(), any(PageQuery.class), eq(false));
        verifyNoInteractions(ownership);
    }

    @Test
    @DisplayName("上下文无登录用户时新增商品返回 403，不落库")
    void createProduct_returns403WhenContextEmpty() throws Exception {
        mockMvc.perform(
                        post("/api/v1/merchant/shops/10/products")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"招牌牛肉饭\",\"price\":36}"))
                .andExpect(status().isForbidden());

        verify(dishService, never()).createProduct(any(), any(), any());
    }

    @Test
    @DisplayName("上下文无登录用户时修改商品返回 403，不落库")
    void updateProduct_returns403WhenContextEmpty() throws Exception {
        mockMvc.perform(
                        patch("/api/v1/merchant/products/100")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"改名\"}"))
                .andExpect(status().isForbidden());

        verify(dishService, never()).updateProduct(any(), any(), any());
    }

    @Test
    @DisplayName("上下文无登录用户时删除商品返回 403，不落库")
    void deleteProduct_returns403WhenContextEmpty() throws Exception {
        mockMvc.perform(delete("/api/v1/merchant/products/100")).andExpect(status().isForbidden());

        verify(dishService, never()).deleteProduct(any(), any());
    }
}
