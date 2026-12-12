package elm.alert;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 启动级集成测试：真正拉起 Spring 容器，用 H2（MySQL 兼容模式）跑通
 * 控制器 → 服务 → MyBatis-Plus 映射 → 表，验证单元测试覆盖不到的装配与映射问题。
 *
 * <p>网关地址指向一个不可达端口，采集器会失败但不会影响接口；调度周期调大，避免干扰断言。
 */
@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:elm_alert_it;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
            "spring.datasource.driver-class-name=org.h2.Driver",
            "spring.datasource.username=sa",
            "spring.datasource.password=",
            "spring.sql.init.mode=always",
            "spring.sql.init.schema-locations=classpath:alert-it-schema.sql",
            "spring.cloud.nacos.discovery.enabled=false",
            "elm.alert.gateway-url=http://127.0.0.1:1",
            "elm.alert.collect-interval-ms=3600000",
            "elm.alert.evaluate-interval-ms=3600000"
        })
@AutoConfigureMockMvc
class AlertServiceIntegrationTest {
    private static final String HEADER_ID = "X-User-Id";
    private static final String HEADER_ROLE = "X-User-Role";

    @Autowired private MockMvc mvc;

    @Test
    void seededRulesAreReadableByAdministrator() throws Exception {
        mvc.perform(
                        get("/api/v1/admin/api-alerts/rules")
                                .header(HEADER_ID, 1)
                                .header(HEADER_ROLE, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.metric == 'ERROR_RATE')]").exists())
                .andExpect(jsonPath("$.data[?(@.metric == 'AVG_LATENCY')]").exists());
    }

    @Test
    void rejectsCustomerAndAnonymousCallers() throws Exception {
        mvc.perform(
                        get("/api/v1/admin/api-alerts/rules")
                                .header(HEADER_ID, 2)
                                .header(HEADER_ROLE, "CUSTOMER"))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/admin/api-alerts/rules")).andExpect(status().isUnauthorized());
    }

    @Test
    void createsRuleIntoDatabaseAndRejectsUnknownMetric() throws Exception {
        mvc.perform(
                        post("/api/v1/admin/api-alerts/rules")
                                .header(HEADER_ID, 1)
                                .header(HEADER_ROLE, "ADMIN")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"支付失败\",\"metric\":\"PAYMENT_FAILURE\","
                                                + "\"threshold\":1,\"windowSeconds\":60}"))
                .andExpect(status().isBadRequest());

        mvc.perform(
                        post("/api/v1/admin/api-alerts/rules")
                                .header(HEADER_ID, 1)
                                .header(HEADER_ROLE, "ADMIN")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"集成测试规则\",\"metric\":\"error_rate\","
                                                + "\"threshold\":8,\"windowSeconds\":120}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.metric").value("ERROR_RATE"))
                .andExpect(jsonPath("$.data.endpointPattern").value("/**"))
                .andExpect(jsonPath("$.data.channels").value("LOG"));

        mvc.perform(
                        get("/api/v1/admin/api-alerts/rules")
                                .header(HEADER_ID, 1)
                                .header(HEADER_ROLE, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.name == '集成测试规则')]").exists());
    }

    @Test
    void overviewEventsAndManualEvaluationAreAvailable() throws Exception {
        mvc.perform(
                        get("/api/v1/admin/api-alerts/overview")
                                .header(HEADER_ID, 1)
                                .header(HEADER_ROLE, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").isNumber())
                .andExpect(jsonPath("$.data.latest").isArray());

        mvc.perform(
                        get("/api/v1/admin/api-alerts/events")
                                .header(HEADER_ID, 1)
                                .header(HEADER_ROLE, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records").isArray());

        mvc.perform(
                        post("/api/v1/admin/api-alerts/evaluate")
                                .header(HEADER_ID, 1)
                                .header(HEADER_ROLE, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(0));
    }

    @Test
    void togglesRuleStatusThroughDatabase() throws Exception {
        String created =
                mvc.perform(
                                post("/api/v1/admin/api-alerts/rules")
                                        .header(HEADER_ID, 1)
                                        .header(HEADER_ROLE, "ADMIN")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\"停用测试规则\",\"metric\":\"REQUEST_COUNT\","
                                                        + "\"threshold\":1000,\"windowSeconds\":60}"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        long id =
                com.jayway.jsonpath.JsonPath.parse(created)
                        .read("$.data.id", Number.class)
                        .longValue();

        mvc.perform(
                        patch("/api/v1/admin/api-alerts/rules/" + id + "/status")
                                .header(HEADER_ID, 1)
                                .header(HEADER_ROLE, "ADMIN")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"enabled\":false}"))
                .andExpect(status().isOk());

        mvc.perform(
                        get("/api/v1/admin/api-alerts/rules")
                                .header(HEADER_ID, 1)
                                .header(HEADER_ROLE, "ADMIN"))
                .andExpect(
                        jsonPath(
                                        "$.data[?(@.id == " + id + ")].enabled")
                                .value(org.hamcrest.Matchers.contains(false)));
    }
}
