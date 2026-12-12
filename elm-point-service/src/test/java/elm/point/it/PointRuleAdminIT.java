package elm.point.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.api.dto.PointDeduction;
import elm.api.dto.PointDeductionResult;
import elm.common.auth.IdentityHeaders;
import elm.common.event.OrderCompletedEvent;
import elm.point.service.PointAwardService;
import elm.point.service.PointDeductionService;
import elm.point.service.PointLedgerService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:point_rule_admin;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.cloud.nacos.discovery.enabled=false",
    "spring.cloud.discovery.enabled=false",
    "spring.cloud.service-registry.auto-registration.enabled=false",
    "spring.autoconfigure.exclude=org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration",
    "elm.points.expiry.cron=-",
    "seata.enabled=false",
    "spring.cloud.alibaba.seata.enabled=false"
})
@AutoConfigureMockMvc
@Sql("/point-test-schema.sql")
class PointRuleAdminIT {

    private static final String RULES = "/api/v1/admin/point-rules";
    private static final String BASE_EARN = """
            {"name":"基础积分","ruleType":"EARN","channel":"ORDER","earnType":"RATIO",
             "ratio":1,"validDays":365,"minOrderAmount":0,"enabled":true}
            """;
    private static final String PROMOTION = """
            {"name":"限时奖励","ruleType":"EARN","channel":"ORDER","earnType":"FIXED",
             "fixedPoints":35,"validDays":30,"minOrderAmount":0,"enabled":true,
             "effectiveFrom":"2026-12-10","effectiveTo":"2026-12-12"}
            """;
    private static final String DEDUCT = """
            {"name":"默认抵扣","ruleType":"DEDUCT","channel":"ORDER","pointsPerYuan":200,
             "maxDeductRatio":0.1,"minOrderAmount":0,"enabled":true}
            """;

    @Autowired private PointAwardService awards;
    @Autowired private PointDeductionService deductions;
    @Autowired private PointLedgerService ledger;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;

    @Test
    void protectsRuleQueriesAndWritesFromNonAdmins() throws Exception {
        mvc.perform(get(RULES)).andExpect(status().isUnauthorized());
        mvc.perform(get(RULES).header(IdentityHeaders.USER_ID, "1")
                        .header(IdentityHeaders.USER_ROLE, "CUSTOMER")).andExpect(status().isForbidden());
        mvc.perform(post(RULES).contentType(MediaType.APPLICATION_JSON).content(BASE_EARN)
                        .header(IdentityHeaders.USER_ID, "2").header(IdentityHeaders.USER_ROLE, "MERCHANT"))
                .andExpect(status().isForbidden());
        list().andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void promotionCanBeCreatedEditedAndDisabledWithRealOrderAwards() throws Exception {
        create(BASE_EARN).andExpect(status().isOk());
        String data = create(PROMOTION).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fixedPoints").value(35))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(data).path("data").path("id").asLong();
        assertThat(id).isPositive();

        award("before-edit", "2026-12-12T18:00:00");
        edit(id, PROMOTION.replace("\"fixedPoints\":35", "\"fixedPoints\":50"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.fixedPoints").value(50));
        award("after-edit", "2026-12-12T18:05:00");
        award("outside-window", "2026-12-13T09:00:00");

        enabled(id, false).andExpect(status().isOk());
        enabled(id, false).andExpect(status().isOk());
        award("after-disable", "2026-12-12T18:10:00");

        list().andExpect(status().isOk()).andExpect(jsonPath("$.data[0].enabled").value(false))
                .andExpect(jsonPath("$.data[1].name").value("基础积分"));
        assertThat(jdbc.queryForList("SELECT points FROM point_lots ORDER BY id", Integer.class))
                .containsExactly(35, 50, 10, 10);
        assertThat(jdbc.queryForObject("SELECT expires_at FROM point_lots WHERE source_no='after-edit'",
                LocalDateTime.class)).isEqualTo(LocalDateTime.of(2027, 1, 11, 18, 5));
    }

    @Test
    void administratorConfiguredRateAndCapAffectDeduction() throws Exception {
        create(DEDUCT).andExpect(status().isOk()).andExpect(jsonPath("$.data.maxDeductRatio").value(0.1));
        ledger.earn(1L, "ORDER", "SEED", 400, LocalDateTime.now().plusDays(10));

        assertThat(deductions.deduct(new PointDeduction("USE-RULE", 1L, 1000L, 400)))
                .isEqualTo(new PointDeductionResult(200, 100));
    }

    @Test
    void rejectsInvalidWindowsAndParametersWithoutChangingRules() throws Exception {
        create(PROMOTION.replace("2026-12-10", "2026-12-20")).andExpect(status().isBadRequest());
        create(BASE_EARN.replace("\"ratio\":1", "\"ratio\":-1")).andExpect(status().isBadRequest());
        create(BASE_EARN.replace("\"ratio\":1", "\"ratio\":1.00001")).andExpect(status().isBadRequest());
        create(DEDUCT.replace("\"maxDeductRatio\":0.1", "\"maxDeductRatio\":1.1"))
                .andExpect(status().isBadRequest());
        create(DEDUCT.replace("\"channel\":\"ORDER\"", "\"channel\":\"COMMENT\""))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_rules", Integer.class)).isZero();
    }

    @Test
    void missingRuleReturnsNotFoundAndMissingStatusIsRejected() throws Exception {
        edit(999, BASE_EARN).andExpect(status().isNotFound());
        enabled(999, true).andExpect(status().isNotFound());
        mvc.perform(patch(RULES + "/999/status").contentType(MediaType.APPLICATION_JSON).content("{}")
                        .header(IdentityHeaders.USER_ID, "100")
                        .header(IdentityHeaders.USER_ROLE, "ADMIN"))
                .andExpect(status().isBadRequest());
    }

    private void award(String number, String completedAt) {
        awards.awardCompletedOrder(new OrderCompletedEvent(number, 1L, 1000L, completedAt));
    }

    private ResultActions list() throws Exception {
        return mvc.perform(get(RULES).header(IdentityHeaders.USER_ID, "100")
                .header(IdentityHeaders.USER_ROLE, "ADMIN"));
    }

    private ResultActions create(String payload) throws Exception {
        return mvc.perform(post(RULES).contentType(MediaType.APPLICATION_JSON).content(payload)
                .header(IdentityHeaders.USER_ID, "100").header(IdentityHeaders.USER_ROLE, "ADMIN"));
    }

    private ResultActions edit(long id, String payload) throws Exception {
        return mvc.perform(put(RULES + "/" + id).contentType(MediaType.APPLICATION_JSON).content(payload)
                .header(IdentityHeaders.USER_ID, "100").header(IdentityHeaders.USER_ROLE, "ADMIN"));
    }

    private ResultActions enabled(long id, boolean enabled) throws Exception {
        return mvc.perform(patch(RULES + "/" + id + "/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":" + enabled + "}")
                .header(IdentityHeaders.USER_ID, "100").header(IdentityHeaders.USER_ROLE, "ADMIN"));
    }
}
