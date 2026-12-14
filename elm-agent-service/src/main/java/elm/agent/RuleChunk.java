package elm.agent;

/** 初代最简规则文本切片（仅包含切片编号与原始截取文本，不含章节路径）。 */
public record RuleChunk(String id, String content) {}
