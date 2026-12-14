package elm.agent;

import java.util.List;

/**
 * 基于 Markdown 标题层级与中文句界重叠的规则文档切分器。
 */
public class MarkdownRuleChunker {
    public static final int DEFAULT_MAX_CHUNK_CHARS = 220;
    public static final int DEFAULT_OVERLAP_SENTENCES = 1;

    private final int maxChunkChars;
    private final int overlapSentences;

    public MarkdownRuleChunker() {
        this(DEFAULT_MAX_CHUNK_CHARS, DEFAULT_OVERLAP_SENTENCES);
    }

    public MarkdownRuleChunker(int maxChunkChars, int overlapSentences) {
        this.maxChunkChars = maxChunkChars;
        this.overlapSentences = overlapSentences;
    }

    public int maxChunkChars() {
        return maxChunkChars;
    }

    public int overlapSentences() {
        return overlapSentences;
    }

    public List<RuleChunk> chunk(String markdown) {
        throw new UnsupportedOperationException("TODO");
    }

    public List<RuleChunk> chunkResource(String classpathLocation) {
        throw new UnsupportedOperationException("TODO");
    }
}
