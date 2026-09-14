package elm.coupon.support;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 任务增幅配置在库里是 JSON 字符串，这里做序列化/反序列化 */
public final class TaskRules {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private TaskRules() {
    }

    /** JSON → 任务 → 增幅（分）。null/空串返回空 map */
    public static Map<String, Long> parse(String json) {
        if (json == null || json.trim().isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<LinkedHashMap<String, Long>>() { });
        } catch (Exception e) {
            throw new IllegalStateException("任务增幅配置不是合法 JSON：" + json, e);
        }
    }

    public static String toJson(Map<String, Long> rules) {
        try {
            return MAPPER.writeValueAsString(rules);
        } catch (Exception e) {
            throw new IllegalStateException("任务增幅配置序列化失败", e);
        }
    }
}
