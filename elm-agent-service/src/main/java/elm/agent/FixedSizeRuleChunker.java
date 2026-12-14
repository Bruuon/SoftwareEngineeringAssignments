package elm.agent;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 初代最简固定字数切分器：按固定字符长度直接硬切纯文本，无句界识别与上下文重叠。 */
public class FixedSizeRuleChunker {
    public static final int DEFAULT_CHUNK_SIZE = 90;

    private final int chunkSize;

    public FixedSizeRuleChunker() {
        this(DEFAULT_CHUNK_SIZE);
    }

    public FixedSizeRuleChunker(int chunkSize) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("chunkSize must be positive");
        }
        this.chunkSize = chunkSize;
    }

    public int chunkSize() {
        return chunkSize;
    }

    public List<RuleChunk> chunkResource(String classpathLocation) {
        try (InputStream stream =
                FixedSizeRuleChunker.class.getClassLoader().getResourceAsStream(classpathLocation)) {
            if (stream == null) {
                throw new IllegalStateException("找不到规则文本资源: " + classpathLocation);
            }
            return chunk(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException error) {
            throw new IllegalStateException("读取规则文本失败: " + classpathLocation, error);
        }
    }

    public List<RuleChunk> chunk(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String compact = text.replaceAll("\\s*\\R+\\s*", "").strip();
        List<RuleChunk> chunks = new ArrayList<>();
        int index = 1;
        for (int start = 0; start < compact.length(); start += chunkSize) {
            int end = Math.min(start + chunkSize, compact.length());
            chunks.add(new RuleChunk("rule:chunk-" + index++, compact.substring(start, end)));
        }
        return List.copyOf(chunks);
    }
}
