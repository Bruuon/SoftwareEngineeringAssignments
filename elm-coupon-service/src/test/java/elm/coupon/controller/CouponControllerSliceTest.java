package elm.coupon.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.GlobalExceptionHandler;
import elm.common.exception.BusinessException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.coupon.constant.CouponStatus;
import elm.coupon.constant.CouponType;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.service.CouponGrantService;
import elm.coupon.service.CouponInflateService;
import elm.coupon.service.CouponQueryService;
import elm.coupon.service.CouponTemplateService;
import elm.coupon.vo.CouponVO;
import elm.coupon.vo.InflateResultVO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;

/** 顾客端红包接口切片测试 */
@Import({GlobalExceptionHandler.class, elm.coupon.config.CouponRuntimeConfig.class})
@WebMvcTest(CouponController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("我的红包接口 CouponController")
class CouponControllerSliceTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private CouponGrantService grantService;

    @MockBean private CouponQueryService queryService;

    @MockBean private CouponTemplateService templateService;

    @MockBean private CouponInflateService inflateService;

    // ---------------- 领取 ----------------

    @Test
    @DisplayName("领取成功返回 201，响应是对外 VO：有券码与元为单位的面额，没有内部 id")
    void claim_returns201WithVo() throws Exception {
        when(grantService.claim(eq(11L), eq("req-1"))).thenReturn(coupon());
        when(templateService.getById(11L)).thenReturn(template());

        mockMvc.perform(
                        post("/api/v1/coupons/claims")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"templateId\":11,\"requestId\":\"req-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value("ABCDEFGHJKMNPQRSTUVW"))
                .andExpect(jsonPath("$.data.faceValue").value(12.00))
                .andExpect(jsonPath("$.data.templateName").value("满 30 减 12"))
                .andExpect(jsonPath("$.data.id").doesNotExist())
                .andExpect(jsonPath("$.data.userId").doesNotExist())
                .andExpect(jsonPath("$.data.requestId").doesNotExist());
    }

    @Test
    @DisplayName("未带 requestId 时服务端生成一个，仍能领取")
    void claim_generatesRequestIdWhenAbsent() throws Exception {
        when(grantService.claim(anyLong(), anyString())).thenReturn(coupon());
        when(templateService.getById(11L)).thenReturn(template());

        mockMvc.perform(
                        post("/api/v1/coupons/claims")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"templateId\":11}"))
                .andExpect(status().isCreated());

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(grantService).claim(eq(11L), captor.capture());
        assertFalse(captor.getValue().isEmpty());
    }

    @Test
    @DisplayName("缺少 templateId 返回 400，不调用 Service")
    void claim_returns400WhenNoTemplateId() throws Exception {
        mockMvc.perform(
                        post("/api/v1/coupons/claims")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"requestId\":\"req-1\"}"))
                .andExpect(status().isBadRequest());

        verify(grantService, never()).claim(any(), any());
    }

    @Test
    @DisplayName("已抢完返回 409")
    void claim_returns409WhenSoldOut() throws Exception {
        when(grantService.claim(anyLong(), anyString())).thenThrow(new BusinessException("已抢完"));

        mockMvc.perform(
                        post("/api/v1/coupons/claims")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"templateId\":11,\"requestId\":\"req-1\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("已抢完"));
    }

    @Test
    @DisplayName("达到限领返回 409")
    void claim_returns409WhenOverLimit() throws Exception {
        when(grantService.claim(anyLong(), anyString())).thenThrow(new BusinessException("已达领取上限"));

        mockMvc.perform(
                        post("/api/v1/coupons/claims")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"templateId\":11,\"requestId\":\"req-1\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("模板不存在返回 404")
    void claim_returns404WhenTemplateMissing() throws Exception {
        when(grantService.claim(anyLong(), anyString()))
                .thenThrow(new NotFoundException("红包模板不存在"));

        mockMvc.perform(
                        post("/api/v1/coupons/claims")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"templateId\":99,\"requestId\":\"req-1\"}"))
                .andExpect(status().isNotFound());
    }

    // ---------------- 我的红包 ----------------

    @Test
    @DisplayName("我的红包返回 200 与数组，tab 透传给 Service")
    void listMine_returns200AndPassesTab() throws Exception {
        CouponVO vo = new CouponVO();
        vo.setCode("ABC");
        vo.setStatus(CouponStatus.USED);
        when(queryService.listMine("used")).thenReturn(Collections.singletonList(vo));

        mockMvc.perform(get("/api/v1/coupons").param("tab", "used"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].code").value("ABC"));

        verify(queryService).listMine("used");
    }

    @Test
    @DisplayName("不传 tab 时透传 null，由 Service 决定默认值")
    void listMine_passesNullWhenNoTab() throws Exception {
        when(queryService.listMine(any())).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/v1/coupons"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(queryService).listMine(captor.capture());
        assertEquals(null, captor.getValue());
    }

    @Test
    @DisplayName("tab 不认识返回 400")
    void listMine_returns400OnUnknownTab() throws Exception {
        when(queryService.listMine("all")).thenThrow(new ParamException("未知的 tab"));

        mockMvc.perform(get("/api/v1/coupons").param("tab", "all"))
                .andExpect(status().isBadRequest());
    }

    // ---------------- 膨胀 ----------------

    @Test
    @DisplayName("膨胀成功返回 200，带前后面额、增幅、新有效期与剩余次数")
    void inflate_returns200WithResult() throws Exception {
        InflateResultVO result = new InflateResultVO();
        result.setCode("ABC");
        result.setBefore(new BigDecimal("5.00"));
        result.setAfter(new BigDecimal("8.00"));
        result.setDelta(new BigDecimal("3.00"));
        result.setRemainingTimes(1);
        when(inflateService.inflate("ABC", "req-1", null)).thenReturn(result);

        mockMvc.perform(
                        post("/api/v1/coupons/ABC/inflations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"requestId\":\"req-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.before").value(5.00))
                .andExpect(jsonPath("$.data.after").value(8.00))
                .andExpect(jsonPath("$.data.delta").value(3.00))
                .andExpect(jsonPath("$.data.remainingTimes").value(1));
    }

    @Test
    @DisplayName("CR-4 任务类型透传给 Service")
    void inflate_passesTaskType() throws Exception {
        InflateResultVO result = new InflateResultVO();
        result.setTaskType("SHARE");
        when(inflateService.inflate("ABC", "req-1", "SHARE")).thenReturn(result);

        mockMvc.perform(
                        post("/api/v1/coupons/ABC/inflations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"requestId\":\"req-1\",\"taskType\":\"SHARE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.taskType").value("SHARE"));
    }

    @Test
    @DisplayName("膨胀必须带 requestId，缺失返回 400 且不调用 Service")
    void inflate_returns400WhenNoRequestId() throws Exception {
        mockMvc.perform(
                        post("/api/v1/coupons/ABC/inflations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isBadRequest());

        verify(inflateService, never()).inflate(any(), any(), any());
    }

    @Test
    @DisplayName("次数用尽 / 已达上限 / 不可膨胀返回 409")
    void inflate_returns409OnBusinessRule() throws Exception {
        when(inflateService.inflate(anyString(), anyString(), any()))
                .thenThrow(new BusinessException("膨胀次数已用完"));

        mockMvc.perform(
                        post("/api/v1/coupons/ABC/inflations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"requestId\":\"req-1\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("膨胀次数已用完"));
    }

    @Test
    @DisplayName("膨胀他人的券返回 403")
    void inflate_returns403ForOthers() throws Exception {
        when(inflateService.inflate(anyString(), anyString(), any()))
                .thenThrow(new elm.common.exception.ForbiddenException("无权操作"));

        mockMvc.perform(
                        post("/api/v1/coupons/ABC/inflations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"requestId\":\"req-1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("券码不存在返回 404")
    void inflate_returns404WhenMissing() throws Exception {
        when(inflateService.inflate(anyString(), anyString(), any()))
                .thenThrow(new NotFoundException("红包不存在"));

        mockMvc.perform(
                        post("/api/v1/coupons/NOPE/inflations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"requestId\":\"req-1\"}"))
                .andExpect(status().isNotFound());
    }

    // ---------------- 夹具 ----------------

    @Test
    @DisplayName("requestId 是空白串时按缺失处理，服务端补一个")
    void claim_generatesRequestIdWhenBlank() throws Exception {
        when(grantService.claim(anyLong(), anyString())).thenReturn(coupon());
        when(templateService.getById(11L)).thenReturn(template());

        mockMvc.perform(
                        post("/api/v1/coupons/claims")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"templateId\":11,\"requestId\":\"   \"}"))
                .andExpect(status().isCreated());

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(grantService).claim(eq(11L), captor.capture());
        assertFalse(captor.getValue().trim().isEmpty());
    }

    @Test
    @DisplayName("膨胀的 requestId 是空白串同样返回 400，幂等键不代补")
    void inflate_returns400WhenRequestIdBlank() throws Exception {
        mockMvc.perform(
                        post("/api/v1/coupons/ABC/inflations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"requestId\":\"   \"}"))
                .andExpect(status().isBadRequest());

        verify(inflateService, never()).inflate(any(), any(), any());
    }

    private Coupon coupon() {
        Coupon c = new Coupon();
        c.setId(500L);
        c.setCode("ABCDEFGHJKMNPQRSTUVW");
        c.setTemplateId(11L);
        c.setUserId(1L);
        c.setRequestId("req-1");
        c.setFaceValue(1200L);
        c.setStatus(CouponStatus.UNUSED);
        c.setValidFrom(LocalDateTime.of(2026, 3, 1, 10, 0));
        c.setValidTo(LocalDateTime.of(2026, 3, 4, 10, 0));
        c.setInflateCount(0);
        return c;
    }

    private CouponTemplate template() {
        CouponTemplate t = new CouponTemplate();
        t.setId(11L);
        t.setName("满 30 减 12");
        t.setType(CouponType.FULL_REDUCTION);
        t.setFaceValue(1200L);
        t.setThreshold(3000L);
        t.setInflatable(false);
        return t;
    }
}
