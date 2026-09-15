package elm.controller;

import elm.common.PageResult;
import elm.common.exception.NotFoundException;
import elm.dto.ShopListItemDTO;
import elm.service.ShopService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Collections;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 顾客侧店铺浏览接口切片测试。列表与详情对游客开放，不做角色校验 */
@WebMvcTest(ShopBrowseController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("顾客店铺浏览接口 ShopBrowseController")
class ShopBrowseControllerSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ShopService shopService;

    @Test
    @DisplayName("店铺列表返回分页结果，起送价与配送费一并带出")
    void list_returnsPagedShops() throws Exception {
        when(shopService.listAvailableShops(1, 1, 10))
                .thenReturn(new PageResult<>(Collections.singletonList(item()), 1L, 1, 10));

        mockMvc.perform(get("/api/v1/shops")
                        .param("status", "1")
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].shopName").value("测试小馆"))
                .andExpect(jsonPath("$.data.records[0].minOrderAmount").value(20.00))
                .andExpect(jsonPath("$.data.records[0].deliveryFee").value(3.00));

        verify(shopService).listAvailableShops(1, 1, 10);
    }

    @Test
    @DisplayName("店铺列表：不传参数时三个筛选值都为 null，由 Service 兜默认值")
    void list_passesNullsWhenParamsOmitted() throws Exception {
        when(shopService.listAvailableShops(null, null, null))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L, 1, 10));

        mockMvc.perform(get("/api/v1/shops"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        verify(shopService).listAvailableShops(null, null, null);
    }

    @Test
    @DisplayName("店铺详情返回顾客可见字段")
    void get_returnsShopDetail() throws Exception {
        when(shopService.getCustomerShopDetail(7L)).thenReturn(item());

        mockMvc.perform(get("/api/v1/shops/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(7))
                .andExpect(jsonPath("$.data.shopName").value("测试小馆"))
                .andExpect(jsonPath("$.data.businessStatus").value(1));

        verify(shopService).getCustomerShopDetail(7L);
    }

    @Test
    @DisplayName("店铺详情：店铺不可见时返回 404")
    void get_returns404WhenNotVisible() throws Exception {
        when(shopService.getCustomerShopDetail(999L)).thenThrow(new NotFoundException("店铺不存在"));

        mockMvc.perform(get("/api/v1/shops/999"))
                .andExpect(status().isNotFound());
    }

    private ShopListItemDTO item() {
        ShopListItemDTO dto = new ShopListItemDTO();
        dto.setId(7L);
        dto.setShopName("测试小馆");
        dto.setAddress("软件园一期");
        dto.setPhone("13800138000");
        dto.setBusinessStatus(1);
        dto.setMinOrderAmount(new BigDecimal("20.00"));
        dto.setDeliveryFee(new BigDecimal("3.00"));
        return dto;
    }
}
