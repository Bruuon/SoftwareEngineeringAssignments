package elm.agent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import elm.common.exception.BusinessException;

final class AgentJson {
    static final ObjectMapper JSON = new ObjectMapper();

    private AgentJson() {}

    static ObjectNode object() {
        return JSON.createObjectNode();
    }

    static ArrayNode array() {
        return JSON.createArrayNode();
    }

    static JsonNode parse(String text) {
        try {
            var value = JSON.readTree(text);
            if (value == null || value.isMissingNode()) {
                throw new BusinessException("模型返回了空数据");
            }
            return value;
        } catch (JsonProcessingException invalid) {
            throw new BusinessException("模型返回的数据格式无效");
        }
    }

    static Long shopId(JsonNode arguments) {
        return arguments.hasNonNull("shopId") ? arguments.get("shopId").asLong() : null;
    }

    static JsonNode message(String role, String text) {
        return object().put("role", role).put("content", text);
    }
}
