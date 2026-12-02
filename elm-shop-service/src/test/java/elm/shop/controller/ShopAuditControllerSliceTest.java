package elm.shop.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.LoginUser;
import elm.common.PageResult;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.shop.dto.ShopAuditListItemDTO;
import elm.shop.service.ShopAuditService;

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

/** 店铺修改申请审核接口切片测试（CR-7 店铺变更审核） */
@WebMvcTest(ShopAuditController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("店铺变更审核接口 ShopAuditController")
class ShopAuditControllerSliceTest {

    private final MockMvc mockMvc;

    @MockBean private ShopAuditService shopAuditService;

    @Autowired
    ShopAuditControllerSliceTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    // ==================== 申请列表 ====================

    @Test
    @DisplayName("管理员查待审申请，筛选与分页参数透传")
    void listAudits_passesStatusAndPaging() throws Exception {
        loginAsAdmin();
        when(shopAuditService.listAudits(0, 2, 5))
                .thenReturn(new PageResult<>(Collections.singletonList(item()), 1L, 2, 5));

        mockMvc.perform(
                        get("/api/v1/admin/shop-audits")
                                .param("status", "0")
                                .param("page", "2")
                                .param("pageSize", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].newShopName").value("改名后的店"));

        verify(shopAuditService).listAudits(0, 2, 5);
    }

    @Test
    @DisplayName("不传分页参数时用默认第 1 页 10 条，状态为 null 查全部")
    void listAudits_usesDefaultPaging() throws Exception {
        loginAsAdmin();
        when(shopAuditService.listAudits(null, 1, 10))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L, 1, 10));

        mockMvc.perform(get("/api/v1/admin/shop-audits"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        verify(shopAuditService).listAudits(null, 1, 10);
    }

    @Test
    @DisplayName("申请列表：未登录返回 403")
    void listAudits_returns403WhenAnonymous() throws Exception {
        mockMvc.perform(get("/api/v1/admin/shop-audits")).andExpect(status().isForbidden());

        verify(shopAuditService, never()).listAudits(any(), any(), any());
    }

    @Test
    @DisplayName("申请列表：商家身份返回 403")
    void listAudits_returns403WhenMerchant() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));

        mockMvc.perform(get("/api/v1/admin/shop-audits")).andExpect(status().isForbidden());

        verify(shopAuditService, never()).listAudits(any(), any(), any());
    }

    // ==================== 审核 ====================

    @Test
    @DisplayName("审核通过：状态透传给 Service")
    void audit_passesApproveStatus() throws Exception {
        loginAsAdmin();
        doNothing().when(shopAuditService).audit(3L, 1, null);

        mockMvc.perform(
                        post("/api/v1/admin/shop-audits/3")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.msg").value("审核成功"));

        verify(shopAuditService).audit(3L, 1, null);
    }

    @Test
    @DisplayName("审核拒绝：拒绝原因一并透传")
    void audit_passesRejectReason() throws Exception {
        loginAsAdmin();
        doNothing().when(shopAuditService).audit(3L, 2, "店名涉嫌夸大宣传");

        mockMvc.perform(
                        post("/api/v1/admin/shop-audits/3")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":2,\"reason\":\"店名涉嫌夸大宣传\"}"))
                .andExpect(status().isOk());

        verify(shopAuditService).audit(3L, 2, "店名涉嫌夸大宣传");
    }

    @Test
    @DisplayName("审核：未登录返回 403")
    void audit_returns403WhenAnonymous() throws Exception {
        mockMvc.perform(
                        post("/api/v1/admin/shop-audits/3")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":1}"))
                .andExpect(status().isForbidden());

        verify(shopAuditService, never()).audit(anyLong(), any(), any());
    }

    @Test
    @DisplayName("审核：顾客身份返回 403")
    void audit_returns403WhenCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));

        mockMvc.perform(
                        post("/api/v1/admin/shop-audits/3")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":1}"))
                .andExpect(status().isForbidden());

        verify(shopAuditService, never()).audit(anyLong(), any(), any());
    }

    private void loginAsAdmin() {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.ADMIN));
    }

    private ShopAuditListItemDTO item() {
        ShopAuditListItemDTO dto = new ShopAuditListItemDTO();
        dto.setId(3L);
        dto.setShopId(7L);
        dto.setNewShopName("改名后的店");
        dto.setStatus(0);
        return dto;
    }
}
