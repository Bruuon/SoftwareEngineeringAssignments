package elm.agent;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 基于 Markdown 标题层级与中文句界重叠的规则文档切分器。
 *
 * <p>切分策略包含三部分：
 *
 * <ol>
 *   <li>按 {@code ##} 与 {@code ### 标题 [topic]} 严格隔离不同规则章节，禁止跨主题拼接；
 *   <li>章节超出 {@code maxChunkChars} 时仅在自然句末（{@code 。；！？} 或换行）切分，并携带 {@code overlapSentences}
 *       句前文重叠，避免数字费率或前提条件被拦腰截断；
 *   <li>为每个切片生成注入章节路径前缀的 {@code contextualText}（如 {@code 【虚拟钱包与透支规则 > VIP 透支额度与计息还款】正文}），增强向量检索的语义区分度。
 * </ol>
 */
public class MarkdownRuleChunker {
    public static final int DEFAULT_MAX_CHUNK_CHARS = 220;
    public static final int DEFAULT_OVERLAP_SENTENCES = 1;
    private static final Pattern TOPIC_HEADING =
            Pattern.compile("^(.*?)\\s*\\[([a-zA-Z0-9_\\-]+)]\\s*$");
    private static final Pattern SENTENCE_BOUNDARY = Pattern.compile("(?<=[。；！？\\n])");

    private final int maxChunkChars;
    private final int overlapSentences;

    public MarkdownRuleChunker() {
        this(DEFAULT_MAX_CHUNK_CHARS, DEFAULT_OVERLAP_SENTENCES);
    }

    public MarkdownRuleChunker(int maxChunkChars, int overlapSentences) {
        if (maxChunkChars <= 0) {
            throw new IllegalArgumentException("maxChunkChars must be positive");
        }
        if (overlapSentences < 0) {
            throw new IllegalArgumentException("overlapSentences cannot be negative");
        }
        this.maxChunkChars = maxChunkChars;
        this.overlapSentences = overlapSentences;
    }

    public int maxChunkChars() {
        return maxChunkChars;
    }

    public int overlapSentences() {
        return overlapSentences;
    }

    public List<RuleChunk> chunkResource(String classpathLocation) {
        try (InputStream stream =
                MarkdownRuleChunker.class.getClassLoader().getResourceAsStream(classpathLocation)) {
            if (stream == null) {
                throw new IllegalStateException("找不到平台规则知识库资源: " + classpathLocation);
            }
            return chunk(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException error) {
            throw new IllegalStateException("读取平台规则知识库失败: " + classpathLocation, error);
        }
    }

    public List<RuleChunk> chunk(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return List.of();
        }
        List<RuleChunk> chunks = new ArrayList<>();
        String chapter = "";
        String sectionTitle = "";
        String topic = "";
        StringBuilder body = new StringBuilder();

        for (String rawLine : markdown.split("\\R")) {
            String line = rawLine.strip();
            if (line.startsWith("# ") && !line.startsWith("## ")) {
                flushSection(chunks, chapter, sectionTitle, topic, body);
                sectionTitle = "";
                topic = "";
                continue;
            }
            if (line.startsWith("## ") && !line.startsWith("### ")) {
                flushSection(chunks, chapter, sectionTitle, topic, body);
                chapter = line.substring(3).strip();
                sectionTitle = "";
                topic = "";
                continue;
            }
            if (line.startsWith("### ")) {
                flushSection(chunks, chapter, sectionTitle, topic, body);
                String heading = line.substring(4).strip();
                Matcher matcher = TOPIC_HEADING.matcher(heading);
                if (matcher.matches()) {
                    sectionTitle = matcher.group(1).strip();
                    topic = matcher.group(2).strip();
                } else {
                    sectionTitle = heading;
                    topic = slugify(heading);
                }
                continue;
            }
            if (!line.isEmpty()) {
                if (!body.isEmpty()) {
                    body.append('\n');
                }
                body.append(line);
            }
        }
        flushSection(chunks, chapter, sectionTitle, topic, body);
        return List.copyOf(chunks);
    }

    private void flushSection(
            List<RuleChunk> out,
            String chapter,
            String sectionTitle,
            String topic,
            StringBuilder body) {
        String text = body.toString().strip();
        body.setLength(0);
        if (text.isEmpty() || topic.isEmpty()) {
            return;
        }
        String breadcrumb =
                chapter.isEmpty()
                        ? sectionTitle
                        : (sectionTitle.isEmpty() ? chapter : chapter + " > " + sectionTitle);
        String compactText = text.replaceAll("\\s*\\n+\\s*", "");
        if (compactText.length() <= maxChunkChars) {
            out.add(buildChunk("rule:" + topic, topic, breadcrumb, compactText));
            return;
        }

        List<String> sentences = splitSentences(text);
        if (sentences.size() <= 1) {
            out.add(buildChunk("rule:" + topic, topic, breadcrumb, compactText));
            return;
        }

        List<String> subContents = new ArrayList<>();
        int start = 0;
        while (start < sentences.size()) {
            StringBuilder window = new StringBuilder();
            int end = start;
            while (end < sentences.size()) {
                String sentence = sentences.get(end);
                if (!window.isEmpty() && window.length() + sentence.length() > maxChunkChars) {
                    break;
                }
                window.append(sentence);
                end++;
                if (window.length() >= maxChunkChars) {
                    break;
                }
            }
            subContents.add(window.toString());
            if (end >= sentences.size()) {
                break;
            }
            int nextStart = Math.max(start + 1, end - overlapSentences);
            while (nextStart < end
                    && lengthBetween(sentences, nextStart, end)
                                    + sentences.get(end).length()
                            > maxChunkChars) {
                nextStart++;
            }
            start = nextStart;
        }

        if (subContents.size() == 1) {
            out.add(buildChunk("rule:" + topic, topic, breadcrumb, subContents.get(0)));
            return;
        }
        for (int index = 0; index < subContents.size(); index++) {
            String chunkId = "rule:" + topic + "#" + (index + 1);
            out.add(buildChunk(chunkId, topic, breadcrumb, subContents.get(index)));
        }
    }

    private static int lengthBetween(List<String> sentences, int from, int to) {
        int sum = 0;
        for (int i = from; i < to; i++) {
            sum += sentences.get(i).length();
        }
        return sum;
    }

    private static List<String> splitSentences(String text) {
        List<String> result = new ArrayList<>();
        for (String piece : SENTENCE_BOUNDARY.split(text)) {
            String cleaned = piece.strip();
            if (!cleaned.isEmpty()) {
                result.add(cleaned);
            }
        }
        return result;
    }

    private static RuleChunk buildChunk(
            String id, String topic, String breadcrumb, String content) {
        String contextual =
                breadcrumb.isEmpty() ? content : "【" + breadcrumb + "】" + content;
        return new RuleChunk(id, topic, breadcrumb, content, contextual);
    }

    private static String slugify(String heading) {
        String slug =
                heading.toLowerCase(Locale.ROOT)
                        .replaceAll("[^a-z0-9\\u4e00-\\u9fa5]+", "_")
                        .replaceAll("^_+|_+$", "");
        return slug.isEmpty() ? "section" : slug;
    }
}
