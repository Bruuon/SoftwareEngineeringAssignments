package elm.shop.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.UserContext;
import elm.shop.service.CategoryService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 分类接口的兜底分支测试。
 *
 * `CategoryControllerTest` 走全链路，未登录请求会被 IdentityFilter 拦下，
 * Controller 里 `loginUser == null` 那一侧分支执行不到。这里关掉过滤器直接打 Controller，
 * 验证过滤器万一被绕过时三个写接口仍然拒绝，而不是拿着 null 去取商家 ID。
 */
@WebMvcTest(CategoryController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("分类接口兜底分支 CategoryController")
class CategoryControllerSliceTest {

    private final MockMvc mockMvc;

    @MockBean private CategoryService categoryService;

    @Autowired
    CategoryControllerSliceTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    @Test
    @DisplayName("上下文无登录用户时新增分类返回 403，不落库")
    void create_returns403WhenContextEmpty() throws Exception {
        mockMvc.perform(
                        post("/api/v1/merchant/shops/10/categories")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"type\":1,\"name\":\"热销\"}"))
                .andExpect(status().isForbidden());

        verify(categoryService, never()).create(any(), any(), any());
    }

    @Test
    @DisplayName("上下文无登录用户时修改分类返回 403，不落库")
    void update_returns403WhenContextEmpty() throws Exception {
        mockMvc.perform(
                        patch("/api/v1/merchant/shops/10/categories/100")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"招牌菜\"}"))
                .andExpect(status().isForbidden());

        verify(categoryService, never()).updateCategory(any(), any(), any(), any());
    }

    @Test
    @DisplayName("上下文无登录用户时删除分类返回 403，不落库")
    void delete_returns403WhenContextEmpty() throws Exception {
        mockMvc.perform(delete("/api/v1/merchant/shops/10/categories/100"))
                .andExpect(status().isForbidden());

        verify(categoryService, never()).deleteCategory(any(), any(), any());
    }
}
