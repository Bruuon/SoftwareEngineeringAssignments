package elm.agent;

import java.util.List;

/** 初代最简固定字数切分器：按固定字符长度直接硬切纯文本，无句界识别与上下文重叠。 */
public class FixedSizeRuleChunker {
    public static final int DEFAULT_CHUNK_SIZE = 90;

    private final int chunkSize;

    public FixedSizeRuleChunker() {
        this(DEFAULT_CHUNK_SIZE);
    }

    public FixedSizeRuleChunker(int chunkSize) {
        this.chunkSize = chunkSize;
    }

    public int chunkSize() {
        return chunkSize;
    }

    public List<RuleChunk> chunk(String text) {
        throw new UnsupportedOperationException("TODO");
    }

    public List<RuleChunk> chunkResource(String classpathLocation) {
        throw new UnsupportedOperationException("TODO");
    }
}
