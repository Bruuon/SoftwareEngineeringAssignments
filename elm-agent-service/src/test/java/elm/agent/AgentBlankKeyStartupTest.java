package elm.agent;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        properties = {
            "elm.agent.dashscope.api-key=",
            "elm.agent.dashscope.model=qwen-plus",
            "spring.cloud.discovery.enabled=false",
            "spring.cloud.nacos.discovery.enabled=false"
        })
@AutoConfigureMockMvc
class AgentBlankKeyStartupTest {
    @Autowired MockMvc mvc;

    @Test
    void startsWithoutCredentialsAndReportsTheDefaultModel() throws Exception {
        mvc.perform(
                        get("/api/v1/agent/status")
                                .header("X-User-Id", "9")
                                .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.configured").value(false))
                .andExpect(jsonPath("$.data.model").value("qwen4-max"))
                .andExpect(jsonPath("$.data.suggestedPrompts.length()").value(4));
    }

    @Test
    void blankKeyReturnsConflictWithoutContactingTheProvider() throws Exception {
        mvc.perform(
                        post("/api/v1/agent/sessions/lunch/messages")
                                .header("X-User-Id", "9")
                                .header("X-User-Role", "CUSTOMER")
                                .contentType("application/json")
                                .content("{\"message\":\"推荐午饭\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("AI 助手尚未配置 API Key，请先在服务端配置 DASHSCOPE_API_KEY"));
    }
}
