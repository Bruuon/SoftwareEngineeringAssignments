package elm.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@DisplayName("统一响应体 Result")
class ResultTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("成功响应携带成功码，data 原样返回且 msg 不为空")
    void success_returnsSuccessCodeAndData() {
        String data = "测试内容";

        Result<String> result = Result.success(data);

        assertEquals(ResultCode.SUCCESS, result.getCode());
        assertSame(data, result.getData(), "data 应原样返回，不做任何包装或复制");
        assertNotNull(result.getMsg(), "成功响应的 msg 不应为 null，否则前端拿到 null 无法展示");
    }

    @Test
    @DisplayName("失败响应携带失败码与错误信息，且不夹带 data")
    void error_returnsFailCodeAndMsg() {
        String msg = "操作出错";

        Result<Void> result = Result.error(msg);

        assertEquals(ResultCode.FAIL, result.getCode());
        assertEquals(msg, result.getMsg());
        assertNull(result.getData(), "失败响应不应携带 data，避免夹带半成品数据");
    }

    @Test
    @DisplayName("序列化后只含 code、msg、data 三个字段")
    void serialize_hasOnlyThreeFields() throws Exception {
        String json = objectMapper.writeValueAsString(Result.success("x"));

        JsonNode node = objectMapper.readTree(json);
        Set<String> actualFields = new HashSet<>();
        Iterator<String> names = node.fieldNames();
        while (names.hasNext()) {
            actualFields.add(names.next());
        }

        Set<String> expectedFields = new HashSet<>(Arrays.asList("code", "msg", "data"));
        assertEquals(expectedFields, actualFields,
                "统一响应体必须且只能有 code/msg/data 三个字段，实际序列化结果：" + json);
    }
}
