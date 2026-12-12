package elm.agent;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.GlobalExceptionHandler;
import elm.common.auth.IdentityFilter;
import elm.common.exception.BusinessException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

class AgentControllerSliceTest {
    static final String BASE = "/api/v1/agent";
    static final String SESSION = BASE + "/sessions/lunch";
    static final String MESSAGES = SESSION + "/messages";
    final ObjectMapper json = new ObjectMapper();
    final AgentServiceImpl agent = mock(AgentServiceImpl.class);
    final ConversationStore sessions = mock(ConversationStore.class);
    final MockMvc mvc =
            MockMvcBuilders.standaloneSetup(new AgentController(agent, sessions))
                    .addFilters(new IdentityFilter(json))
                    .setControllerAdvice(new GlobalExceptionHandler())
                    .build();

    MockHttpServletRequestBuilder customer(MockHttpServletRequestBuilder request) {
        return request.header("X-User-Id", "9").header("X-User-Role", "CUSTOMER");
    }

    MockHttpServletRequestBuilder send(String body) {
        return post(MESSAGES).contentType("application/json").content(body);
    }

    @Test
    void exposesConfigurationAndSuggestedPrompts() throws Exception {
        when(agent.status())
                .thenReturn(
                        json.readTree(
                                """
{"configured":false,"model":"qwen-plus","suggestedPrompts":["预算","免辣","推荐","购物车"]}
"""));
        mvc.perform(customer(get(BASE + "/status")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.configured").value(false))
                .andExpect(jsonPath("$.data.model").value("qwen-plus"))
                .andExpect(jsonPath("$.data.suggestedPrompts.length()").value(4));
    }

    @Test
    void postsAuthenticatedUserAndCurrentShop() throws Exception {
        when(agent.reply(9, "lunch", "推荐", 7L, false))
                .thenReturn(
                        json.readTree(
                                """
                                {"sessionId":"lunch","reply":"茶蛋","cards":[],"toolTraces":["查看菜单"]}
                                """));
        mvc.perform(customer(send("{\"message\":\"推荐\",\"currentShopId\":7}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reply").value("茶蛋"))
                .andExpect(jsonPath("$.data.toolTraces[0]").value("查看菜单"));
    }

    @Test
    void forwardsEvaluationRequestForRetrievedContexts() throws Exception {
        when(agent.reply(9, "lunch", "推荐", null, true))
                .thenReturn(
                        json.readTree(
                                """
                                {"sessionId":"lunch","reply":"牛肉饭","contexts":[{"id":"dish:1"}]}
                                """));
        mvc.perform(customer(send("{\"message\":\"推荐\",\"includeContexts\":true}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contexts[0].id").value("dish:1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"message\":\"\"}", "{\"message\":\"  \"}"})
    void rejectsEmptyMessageBeforeCallingModel(String body) throws Exception {
        mvc.perform(customer(send(body))).andExpect(status().isBadRequest());
        verifyNoInteractions(agent);
    }

    @Test
    void missingKeyProducesConflictWithRemediation() throws Exception {
        when(agent.reply(9, "lunch", "test", null, false))
                .thenThrow(new BusinessException("请配置 DASHSCOPE_API_KEY"));
        mvc.perform(customer(send("{\"message\":\"test\"}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("请配置 DASHSCOPE_API_KEY"));
    }

    @Test
    void readsOnlyCurrentCustomersHistory() throws Exception {
        when(sessions.history(9, "lunch"))
                .thenReturn(List.of(json.readTree("{\"content\":\"推荐\"}")));
        mvc.perform(customer(get(MESSAGES)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].content").value("推荐"));
    }

    @Test
    void clearsOnlyCurrentCustomersHistory() throws Exception {
        mvc.perform(customer(delete(SESSION))).andExpect(status().is2xxSuccessful());
        verify(sessions).clear(9, "lunch");
    }

    @ParameterizedTest
    @ValueSource(strings = {"anonymous", "MERCHANT", "ADMIN"})
    void protectsEveryEndpoint(String role) throws Exception {
        for (var request :
                List.of(
                        get(BASE + "/status"),
                        get(MESSAGES),
                        send("{\"message\":\"test\"}"),
                        delete(SESSION))) {
            boolean anonymous = role.equals("anonymous");
            if (!anonymous) {
                request.header("X-User-Id", "9").header("X-User-Role", role);
            }
            mvc.perform(request).andExpect(status().is(anonymous ? 401 : 403));
        }
        verifyNoInteractions(agent, sessions);
    }
}
