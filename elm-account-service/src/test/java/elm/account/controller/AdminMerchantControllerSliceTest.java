package elm.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.account.dto.AdminReviewDTO;
import elm.account.dto.MerchantResponseDTO;
import elm.account.service.MerchantService;
import elm.common.GlobalExceptionHandler;
import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.NotFoundException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Arrays;

/**
 * 管理员接口切片测试。
 *
 * <p>审核是状态变更而非创建资源，URI 用动作型子资源 `{id}/review`， 避免"对资源本身 POST"这种看不出意图的写法。
 */
@Import(GlobalExceptionHandler.class)
@WebMvcTest(AdminMerchantController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("管理员接口 AdminMerchantController")
class AdminMerchantControllerSliceTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @MockBean private MerchantService merchantService;

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    // ==================== 商家列表 ====================

    @Test
    @DisplayName("管理员查看商家列表返回全部商家")
    void listMerchants_returnsAllMerchants() throws Exception {
        loginAsAdmin();
        when(merchantService.listAll())
                .thenReturn(Arrays.asList(merchant(1L, "一号店"), merchant(2L, "二号店")));

        mockMvc.perform(get("/api/v1/admin/merchants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].merchantName").value("一号店"));

        verify(merchantService).listAll();
    }

    @Test
    @DisplayName("商家列表：非管理员返回 403")
    void listMerchants_returns403WhenNotAdmin() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));

        mockMvc.perform(get("/api/v1/admin/merchants")).andExpect(status().isForbidden());

        verify(merchantService, never()).listAll();
    }

    // ==================== 商家审核 ====================

    @Test
    @DisplayName("审核通过商家：POST /admin/merchants/{id}/review 透传状态")
    void reviewMerchant_passesApproveStatus() throws Exception {
        loginAsAdmin();
        doNothing().when(merchantService).auditMerchant(eq(3L), eq(1), isNull());

        mockMvc.perform(
                        post("/api/v1/admin/merchants/3/review")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(review(1, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.msg").value("审核成功"));

        verify(merchantService).auditMerchant(3L, 1, null);
    }

    @Test
    @DisplayName("审核拒绝商家：拒绝原因一并透传给 Service")
    void reviewMerchant_passesRejectReason() throws Exception {
        loginAsAdmin();
        doNothing().when(merchantService).auditMerchant(eq(3L), eq(2), eq("营业执照不清晰"));

        mockMvc.perform(
                        post("/api/v1/admin/merchants/3/review")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(review(2, "营业执照不清晰"))))
                .andExpect(status().isOk());

        verify(merchantService).auditMerchant(3L, 2, "营业执照不清晰");
    }

    @Test
    @DisplayName("审核商家：非管理员返回 403")
    void reviewMerchant_returns403WhenNotAdmin() throws Exception {
        UserContext.setCurrentUser(new LoginUser(5L, UserRole.MERCHANT));

        mockMvc.perform(
                        post("/api/v1/admin/merchants/3/review")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(review(1, null))))
                .andExpect(status().isForbidden());

        verify(merchantService, never()).auditMerchant(anyLong(), any(), any());
    }

    @Test
    @DisplayName("审核商家：商家不存在返回 404")
    void reviewMerchant_returns404WhenMerchantMissing() throws Exception {
        loginAsAdmin();
        doThrow(new NotFoundException("商家不存在"))
                .when(merchantService)
                .auditMerchant(eq(99L), eq(1), isNull());

        mockMvc.perform(
                        post("/api/v1/admin/merchants/99/review")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(review(1, null))))
                .andExpect(status().isNotFound());
    }

    // ==================== 商家账号治理 ====================

    @Test
    @DisplayName("管理员停用商家账号返回 200")
    void disableMerchant_returns200() throws Exception {
        loginAsAdmin();
        doNothing().when(merchantService).disableMerchant(3L);

        mockMvc.perform(post("/api/v1/admin/merchants/3/disable"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.msg").value("已停用"));

        verify(merchantService).disableMerchant(3L);
    }

    @Test
    @DisplayName("停用商家：未登录返回 403")
    void disableMerchant_returns403WhenAnonymous() throws Exception {
        mockMvc.perform(post("/api/v1/admin/merchants/3/disable"))
                .andExpect(status().isForbidden());

        verify(merchantService, never()).disableMerchant(anyLong());
    }

    @Test
    @DisplayName("管理员启用商家账号返回 200")
    void enableMerchant_returns200() throws Exception {
        loginAsAdmin();
        doNothing().when(merchantService).enableMerchant(3L);

        mockMvc.perform(post("/api/v1/admin/merchants/3/enable"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.msg").value("已启用"));

        verify(merchantService).enableMerchant(3L);
    }

    @Test
    @DisplayName("启用商家：非管理员返回 403")
    void enableMerchant_returns403WhenNotAdmin() throws Exception {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.CUSTOMER));

        mockMvc.perform(post("/api/v1/admin/merchants/3/enable")).andExpect(status().isForbidden());

        verify(merchantService, never()).enableMerchant(anyLong());
    }

    private void loginAsAdmin() {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.ADMIN));
    }

    private AdminReviewDTO review(Integer status, String reason) {
        AdminReviewDTO dto = new AdminReviewDTO();
        dto.setStatus(status);
        dto.setReason(reason);
        return dto;
    }

    private MerchantResponseDTO merchant(Long id, String name) {
        MerchantResponseDTO dto = new MerchantResponseDTO();
        dto.setId(id);
        dto.setMerchantName(name);
        dto.setPhone("13800138000");
        dto.setAuditStatus(0);
        dto.setAccountStatus(0);
        return dto;
    }
}
