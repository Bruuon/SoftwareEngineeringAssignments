package elm.alert.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.alert.engine.AlertEngine;
import elm.alert.entity.AlertEvent;
import elm.alert.service.AlertEventQuery;
import elm.alert.service.AlertEventService;
import elm.alert.service.AlertRuleService;
import elm.common.GlobalExceptionHandler;
import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.auth.IdentityFilter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

class AdminAlertControllerSliceTest {
    private final AlertRuleService rules = mock(AlertRuleService.class);
    private final AlertEventQuery query = mock(AlertEventQuery.class);
    private final AlertEventService events = mock(AlertEventService.class);
    private final AlertEngine engine = mock(AlertEngine.class);

    private final MockMvc mvc =
            MockMvcBuilders.standaloneSetup(new AdminAlertController(rules, query, events, engine))
                    .setControllerAdvice(new GlobalExceptionHandler())
                    .addFilters(new IdentityFilter(new ObjectMapper()))
                    .build();

    @BeforeEach
    void stubCollaborators() {
        when(rules.save(any(), any())).thenAnswer(invocation -> invocation.getArgument(1));
        when(query.page(any(), any(), any()))
                .thenReturn(new PageResult<>(List.of(new AlertEvent()), 1L, 1, 10));
        when(events.overview())
                .thenReturn(new AlertEventService.AlertOverview(6, 2, 4, List.of()));
        when(engine.evaluate()).thenReturn(1);
    }

    @ParameterizedTest
    @CsvSource({
        "GET,/rules",
        "POST,/rules",
        "PUT,/rules/1",
        "PATCH,/rules/1/status",
        "DELETE,/rules/1",
        "GET,/events",
        "PATCH,/events/5/ack",
        "GET,/overview",
        "POST,/evaluate"
    })
    void requiresAdministratorForEachOperation(String method, String path) throws Exception {
        for (String role : new String[] {"ADMIN", "CUSTOMER"}) {
            mvc.perform(
                            request(HttpMethod.valueOf(method), "/api/v1/admin/api-alerts" + path)
                                    .header("X-User-Id", 1)
                                    .header("X-User-Role", role)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"enabled\":true,\"name\":\"下单接口错误率\","
                                                    + "\"metric\":\"ERROR_RATE\",\"threshold\":5,"
                                                    + "\"windowSeconds\":60}"))
                    .andExpect(status().is("ADMIN".equals(role) ? 200 : 403));
        }
    }

    @Test
    void forwardsEventFiltersToQuery() throws Exception {
        mvc.perform(
                        get("/api/v1/admin/api-alerts/events")
                                .header("X-User-Id", 1)
                                .header("X-User-Role", "ADMIN")
                                .param("severity", "CRITICAL")
                                .param("ruleId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        verify(query).page(any(PageQuery.class), eq("CRITICAL"), eq(3L));
    }

    @Test
    void acknowledgesAnEvent() throws Exception {
        mvc.perform(
                        request(HttpMethod.PATCH, "/api/v1/admin/api-alerts/events/5/ack")
                                .header("X-User-Id", 1)
                                .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk());

        verify(events).ack(5L);
    }

    @Test
    void togglesRuleStatus() throws Exception {
        mvc.perform(
                        request(HttpMethod.PATCH, "/api/v1/admin/api-alerts/rules/1/status")
                                .header("X-User-Id", 1)
                                .header("X-User-Role", "ADMIN")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"enabled\":false}"))
                .andExpect(status().isOk());

        verify(rules).status(1L, false);
    }

    @Test
    void manualEvaluationReturnsRaisedCount() throws Exception {
        mvc.perform(
                        request(HttpMethod.POST, "/api/v1/admin/api-alerts/evaluate")
                                .header("X-User-Id", 1)
                                .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(1));
    }
}
