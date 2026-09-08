package elm.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ParamException;
import elm.dto.CategoryResponseDTO;
import elm.filter.LoginCheckFilter;
import elm.service.CategoryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("分类模块 Controller 测试")
class CategoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private CategoryService categoryService;

    @AfterEach
    void tearDown() {
        BaseContext.remove();
    }

    @Test
    @DisplayName("店铺分类列表查询成功返回 200")
    void listByShopId_success_returns200() throws Exception {
        CategoryResponseDTO category = new CategoryResponseDTO();
        category.setId(1L);
        category.setType(1);
        category.setName("热销");
        category.setSort(0);

        when(categoryService.listByShopId(10L, 1))
                .thenReturn(Result.success(Collections.singletonList(category)));

        mockMvc.perform(get("/api/v1/shops/10/categories")
                        .param("type", "1")
                        .session(session(1L, UserRole.CUSTOMER)))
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

        when(categoryService.create(eq(88L), eq(10L), any()))
                .thenReturn(Result.success(response));

        Map<String, Object> body = new HashMap<>();
        body.put("type", 1);
        body.put("name", "热销");
        body.put("sort", 0);
        body.put("merchantId", 999L);

        mockMvc.perform(post("/api/v1/merchant/shops/10/categories")
                        .session(session(88L, UserRole.MERCHANT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.id").value(100))
                .andExpect(jsonPath("$.data.name").value("热销"));

        ArgumentCaptor<elm.dto.CreateCategoryDTO> dtoCaptor =
                ArgumentCaptor.forClass(elm.dto.CreateCategoryDTO.class);
        verify(categoryService).create(eq(88L), eq(10L), dtoCaptor.capture());
        assertEquals("热销", dtoCaptor.getValue().getName());
    }

    @Test
    @DisplayName("未登录访问商家新增分类返回 401")
    void create_withoutLogin_returns401() throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("type", 1);
        body.put("name", "热销");

        mockMvc.perform(post("/api/v1/merchant/shops/10/categories")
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

        mockMvc.perform(post("/api/v1/merchant/shops/10/categories")
                        .session(session(1L, UserRole.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("仅商家可操作"));

        verify(categoryService, never()).create(any(), any(), any());
    }

    @Test
    @DisplayName("Service 抛参数异常时返回 400")
    void listByShopId_whenServiceThrowsParamException_returns400()
            throws Exception {

        when(categoryService.listByShopId(10L, 3))
                .thenThrow(new ParamException("分类类型只能为1或2"));

        mockMvc.perform(get("/api/v1/shops/10/categories")
                        .param("type", "3")
                        .session(session(1L, UserRole.CUSTOMER)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("分类类型只能为1或2"));
    }

    private MockHttpSession session(Long id, UserRole role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(
                LoginCheckFilter.SESSION_KEY,
                new LoginUser(id, role)
        );
        return session;
    }
}
