package elm.coupon.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.GlobalExceptionHandler;
import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.coupon.constant.CouponType;
import elm.coupon.constant.TemplateStatus;
import elm.coupon.constant.ValidMode;
import elm.coupon.dto.CreateTemplateDTO;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.service.CouponTemplateService;
import elm.coupon.vo.ClaimableCouponTemplateVO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

/** 红包模板接口切片测试。过滤器关闭，登录身份直接写 UserContext—— 这里要测的是"管理员才能操作"的角色判断，不是登录本身。 */
@Import(GlobalExceptionHandler.class)
@WebMvcTest(CouponTemplateController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("红包模板接口 CouponTemplateController")
class CouponTemplateControllerSliceTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @MockBean private CouponTemplateService templateService;

    @MockBean private elm.coupon.port.ShopOwnershipPort ownershipPort;

    @BeforeEach
    void loginAsAdmin() {
        UserContext.setCurrentUser(new LoginUser(1L, UserRole.ADMIN));
    }

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    @Test
    @DisplayName("管理员新建模板返回 201，响应含模板 id 与草稿状态")
    void create_returns201() throws Exception {
        CouponTemplate saved = new CouponTemplate();
        saved.setId(11L);
        saved.setName("满 30 减 12");
        saved.setStatus(TemplateStatus.DRAFT);
        when(templateService.create(any(CreateTemplateDTO.class))).thenReturn(saved);

        mockMvc.perform(
                        post("/api/v1/coupon-templates")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.id").value(11))
                .andExpect(jsonPath("$.data.status").value(TemplateStatus.DRAFT));
    }

    @Test
    @DisplayName("顾客调用模板接口返回 403，Service 零调用")
    void create_returns403ForCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(2L, UserRole.CUSTOMER));

        mockMvc.perform(
                        post("/api/v1/coupon-templates")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto())))
                .andExpect(status().isForbidden());

        verify(templateService, never()).create(any());
    }

    @Test
    @DisplayName("商家不能配置平台红包（不带 shopId）")
    void create_returns403ForMerchantWithoutShop() throws Exception {
        UserContext.setCurrentUser(new LoginUser(3L, UserRole.MERCHANT));

        mockMvc.perform(
                        post("/api/v1/coupon-templates")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto())))
                .andExpect(status().isForbidden());
        verify(templateService, never()).create(any());
    }

    @Test
    @DisplayName("商家不能给别人的店配券")
    void create_returns403ForMerchantOnOtherShop() throws Exception {
        UserContext.setCurrentUser(new LoginUser(3L, UserRole.MERCHANT));
        when(ownershipPort.ownsShop(3L, 900004L)).thenReturn(false);
        CreateTemplateDTO dto = dto();
        dto.setShopId(900004L);

        mockMvc.perform(
                        post("/api/v1/coupon-templates")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden());
        verify(templateService, never()).create(any());
    }

    @Test
    @DisplayName("商家给自己的店配专属券返回 201")
    void create_returns201ForMerchantOwnShop() throws Exception {
        UserContext.setCurrentUser(new LoginUser(3L, UserRole.MERCHANT));
        when(ownershipPort.ownsShop(3L, 900004L)).thenReturn(true);
        CouponTemplate saved = new CouponTemplate();
        saved.setId(21L);
        when(templateService.create(any(CreateTemplateDTO.class))).thenReturn(saved);
        CreateTemplateDTO dto = dto();
        dto.setShopId(900004L);

        mockMvc.perform(
                        post("/api/v1/coupon-templates")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(21));
    }

    @Test
    @DisplayName("商家列表必须带自己的 shopId，否则 403")
    void list_returns403ForMerchantWithoutShop() throws Exception {
        UserContext.setCurrentUser(new LoginUser(3L, UserRole.MERCHANT));

        mockMvc.perform(get("/api/v1/coupon-templates")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("商家按自己的 shopId 列表返回 200")
    void list_returns200ForMerchantOwnShop() throws Exception {
        UserContext.setCurrentUser(new LoginUser(3L, UserRole.MERCHANT));
        when(ownershipPort.ownsShop(3L, 900004L)).thenReturn(true);
        when(templateService.list(null, 900004L)).thenReturn(java.util.Collections.emptyList());

        mockMvc.perform(get("/api/v1/coupon-templates").param("shopId", "900004"))
                .andExpect(status().isOk());
        verify(templateService).list(null, 900004L);
    }

    @Test
    @DisplayName("商家上线自己店的券返回 200")
    void changeStatus_returns200ForMerchantOwnTemplate() throws Exception {
        UserContext.setCurrentUser(new LoginUser(3L, UserRole.MERCHANT));
        CouponTemplate t = new CouponTemplate();
        t.setId(21L);
        t.setShopId(900004L);
        when(templateService.getById(21L)).thenReturn(t);
        when(ownershipPort.ownsShop(3L, 900004L)).thenReturn(true);
        doNothing().when(templateService).activate(21L);

        mockMvc.perform(
                        put("/api/v1/coupon-templates/21/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":1}"))
                .andExpect(status().isOk());
        verify(templateService).activate(21L);
    }

    @Test
    @DisplayName("商家动不了平台券或别家的券")
    void changeStatus_returns403ForMerchantOnOtherTemplate() throws Exception {
        UserContext.setCurrentUser(new LoginUser(3L, UserRole.MERCHANT));
        CouponTemplate t = new CouponTemplate();
        t.setId(11L);
        t.setShopId(null);
        when(templateService.getById(11L)).thenReturn(t);

        mockMvc.perform(
                        put("/api/v1/coupon-templates/11/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":1}"))
                .andExpect(status().isForbidden());
        verify(templateService, never()).activate(anyLong());
    }

    @Test
    @DisplayName("配置不合法返回 400")
    void create_returns400WhenInvalid() throws Exception {
        when(templateService.create(any(CreateTemplateDTO.class)))
                .thenThrow(new ParamException("折扣券必须设置封顶金额"));

        mockMvc.perform(
                        post("/api/v1/coupon-templates")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("折扣券必须设置封顶金额"));
    }

    @Test
    @DisplayName("管理员列表返回 200，status 参数透传给 Service")
    void list_returns200() throws Exception {
        CouponTemplate t = new CouponTemplate();
        t.setId(11L);
        t.setName("满 30 减 12");
        when(templateService.list(TemplateStatus.ACTIVE, null))
                .thenReturn(java.util.Collections.singletonList(t));

        mockMvc.perform(get("/api/v1/coupon-templates").param("status", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("满 30 减 12"));
    }

    @Test
    @DisplayName("顾客查运营列表返回 403")
    void list_returns403ForCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(2L, UserRole.CUSTOMER));

        mockMvc.perform(get("/api/v1/coupon-templates")).andExpect(status().isForbidden());
        verify(templateService, never()).list(any(), any());
    }

    @Test
    @DisplayName("顾客查领券中心返回 200")
    void listClaimable_returns200ForCustomer() throws Exception {
        UserContext.setCurrentUser(new LoginUser(2L, UserRole.CUSTOMER));
        ClaimableCouponTemplateVO t = new ClaimableCouponTemplateVO();
        t.setId(12L);
        t.setName("新人无门槛 5 元");
        t.setClaimedCount(1);
        t.setClaimLimit(1);
        t.setClaimable(false);
        t.setUnavailableReason("已达领取上限");
        when(templateService.listClaimable(null))
                .thenReturn(java.util.Collections.singletonList(t));

        mockMvc.perform(get("/api/v1/coupon-templates/claimable"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(12))
                .andExpect(jsonPath("$.data[0].claimedCount").value(1))
                .andExpect(jsonPath("$.data[0].claimLimit").value(1))
                .andExpect(jsonPath("$.data[0].claimable").value(false))
                .andExpect(jsonPath("$.data[0].unavailableReason").value("已达领取上限"));
    }

    @Test
    @DisplayName("领券中心带 shopId 时透传给 Service")
    void listClaimable_passesShopId() throws Exception {
        UserContext.setCurrentUser(new LoginUser(2L, UserRole.CUSTOMER));
        when(templateService.listClaimable(900004L)).thenReturn(java.util.Collections.emptyList());

        mockMvc.perform(get("/api/v1/coupon-templates/claimable").param("shopId", "900004"))
                .andExpect(status().isOk());
        verify(templateService).listClaimable(900004L);
    }

    @Test
    @DisplayName("查询模板返回 200")
    void get_returns200() throws Exception {
        CouponTemplate t = new CouponTemplate();
        t.setId(11L);
        t.setName("满 30 减 12");
        when(templateService.getById(11L)).thenReturn(t);

        mockMvc.perform(get("/api/v1/coupon-templates/11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("满 30 减 12"));
    }

    @Test
    @DisplayName("模板不存在返回 404")
    void get_returns404WhenMissing() throws Exception {
        when(templateService.getById(anyLong())).thenThrow(new NotFoundException("红包模板不存在"));

        mockMvc.perform(get("/api/v1/coupon-templates/99")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("状态置为 1 即上线，置为 2 即暂停，置为 3 即结束")
    void changeStatus_dispatchesByValue() throws Exception {
        doNothing().when(templateService).activate(anyLong());
        doNothing().when(templateService).pause(anyLong());
        doNothing().when(templateService).end(anyLong());

        mockMvc.perform(
                        put("/api/v1/coupon-templates/11/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":1}"))
                .andExpect(status().isOk());
        verify(templateService).activate(11L);

        mockMvc.perform(
                        put("/api/v1/coupon-templates/11/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":2}"))
                .andExpect(status().isOk());
        verify(templateService).pause(11L);

        mockMvc.perform(
                        put("/api/v1/coupon-templates/11/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":3}"))
                .andExpect(status().isOk());
        verify(templateService).end(11L);
    }

    @Test
    @DisplayName("非法的状态流转返回 409")
    void changeStatus_returns409OnIllegalTransition() throws Exception {
        doThrow(new BusinessException("只有生效中的模板可以暂停")).when(templateService).pause(anyLong());

        mockMvc.perform(
                        put("/api/v1/coupon-templates/11/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":2}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("状态值不认识返回 400")
    void changeStatus_returns400OnUnknownStatus() throws Exception {
        mockMvc.perform(
                        put("/api/v1/coupon-templates/11/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":9}"))
                .andExpect(status().isBadRequest());

        verify(templateService, never()).activate(anyLong());
    }

    @Test
    @DisplayName("状态为空返回 400，不调用任何流转")
    void changeStatus_returns400WhenStatusNull() throws Exception {
        mockMvc.perform(
                        put("/api/v1/coupon-templates/11/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isBadRequest());

        verify(templateService, never()).activate(anyLong());
        verify(templateService, never()).pause(anyLong());
        verify(templateService, never()).end(anyLong());
    }

    @Test
    @DisplayName("未登录新建模板返回 403")
    void create_returns403WhenAnonymous() throws Exception {
        UserContext.remove();

        mockMvc.perform(
                        post("/api/v1/coupon-templates")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto())))
                .andExpect(status().isForbidden());

        verify(templateService, never()).create(any());
    }

    @Test
    @DisplayName("未登录查模板列表返回 403")
    void list_returns403WhenAnonymous() throws Exception {
        UserContext.remove();

        mockMvc.perform(get("/api/v1/coupon-templates")).andExpect(status().isForbidden());
    }

    private CreateTemplateDTO dto() {
        CreateTemplateDTO dto = new CreateTemplateDTO();
        dto.setName("满 30 减 12");
        dto.setType(CouponType.FULL_REDUCTION);
        dto.setFaceValue(new BigDecimal("12.00"));
        dto.setThreshold(new BigDecimal("30.00"));
        dto.setValidMode(ValidMode.RELATIVE);
        dto.setValidHours(72);
        dto.setTotalStock(100);
        dto.setPerUserLimit(1);
        return dto;
    }
}
