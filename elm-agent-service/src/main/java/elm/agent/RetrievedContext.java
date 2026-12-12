package elm.agent;

/** 工具检索到的一条证据。id 用于评测命中率，text 用于评测答案是否忠于证据。 */
public record RetrievedContext(String id, String text) {}
