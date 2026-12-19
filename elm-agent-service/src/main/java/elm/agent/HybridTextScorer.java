package elm.agent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 面向中英文混合餐饮与规则短文本的词面 BM25 打分与倒数排名融合（RRF）工具。
 */
final class HybridTextScorer {
    private static final double BM25_K1 = 1.2;
    private static final double BM25_B = 0.75;
    private static final Set<Character> STOP_CHARS =
            Set.of(
                    '想', '吃', '点', '的', '了', '有', '什', '么', '吗', '呢', '呀', '吧', '一', '下',
                    '帮', '我', '推', '荐', '可', '以', '给', '来', '个', '份', '要', '能', '还', '和',
                    '与', '跟', '或', '是', '在', '这', '那', '怎', '样', '多', '少', '几', '请', '问',
                    '买', '用', '会', '被', '把', '到', '去', '里', '上', '中', '很', '太', '比', '较',
                    '最', '不', '没');

    private HybridTextScorer() {}

    record LexicalMatch(double score, int matchedTerms) {}

    /** 提取查询词或文档中的有效中文二元组与英文/数字词元，过滤无意义的口语虚词。 */
    static List<String> tokenize(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        List<String> tokens = new ArrayList<>();
        StringBuilder asciiRun = new StringBuilder();
        StringBuilder cjkRun = new StringBuilder();

        for (int i = 0; i < lower.length(); i++) {
            char ch = lower.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
                flushCjk(cjkRun, tokens);
                asciiRun.append(ch);
            } else if (isCjk(ch)) {
                flushAscii(asciiRun, tokens);
                if (STOP_CHARS.contains(ch)) {
                    flushCjk(cjkRun, tokens);
                } else {
                    cjkRun.append(ch);
                }
            } else {
                flushAscii(asciiRun, tokens);
                flushCjk(cjkRun, tokens);
            }
        }
        flushAscii(asciiRun, tokens);
        flushCjk(cjkRun, tokens);
        return tokens;
    }

    /** 对候选文档集合计算相对于 {@code query} 的 BM25 相关性得分和命中词元数。 */
    static List<LexicalMatch> scoreBm25(String query, List<String> documents) {
        if (documents == null || documents.isEmpty()) {
            return List.of();
        }
        List<String> queryTokens = tokenize(query);
        if (queryTokens.isEmpty()) {
            return documents.stream().map(ignored -> new LexicalMatch(0.0, 0)).toList();
        }
        List<String> uniqueQueryTerms = queryTokens.stream().distinct().toList();

        int docCount = documents.size();
        List<Map<String, Integer>> termFreqs = new ArrayList<>(docCount);
        int[] docLengths = new int[docCount];
        Map<String, Integer> docFreq = new HashMap<>();
        long totalLength = 0;

        for (int i = 0; i < docCount; i++) {
            List<String> docTokens = tokenize(documents.get(i));
            docLengths[i] = docTokens.size();
            totalLength += docTokens.size();
            Map<String, Integer> tf = new HashMap<>();
            for (String token : docTokens) {
                tf.merge(token, 1, Integer::sum);
            }
            for (String term : tf.keySet()) {
                docFreq.merge(term, 1, Integer::sum);
            }
            termFreqs.add(tf);
        }
        double avgDocLen = totalLength == 0 ? 1.0 : (double) totalLength / docCount;

        List<LexicalMatch> results = new ArrayList<>(docCount);
        for (int i = 0; i < docCount; i++) {
            Map<String, Integer> tfMap = termFreqs.get(i);
            double score = 0.0;
            int matched = 0;
            for (String term : uniqueQueryTerms) {
                int tf = tfMap.getOrDefault(term, 0);
                if (tf == 0) {
                    continue;
                }
                matched++;
                int df = docFreq.getOrDefault(term, 0);
                double idf = Math.log(1.0 + (docCount - df + 0.5) / (df + 0.5));
                double denom = tf + BM25_K1 * (1.0 - BM25_B + BM25_B * (docLengths[i] / avgDocLen));
                score += idf * ((tf * (BM25_K1 + 1.0)) / denom);
            }
            results.add(new LexicalMatch(score, matched));
        }
        return results;
    }

    /** 倒数排名融合（RRF）：把向量召回排名列表与词面召回排名列表融合为统一分数字典。 */
    static Map<Integer, Double> rrfScores(
            List<Integer> vectorOrder, List<Integer> lexicalOrder, int k) {
        Map<Integer, Double> fused = new LinkedHashMap<>();
        for (int rank = 0; rank < vectorOrder.size(); rank++) {
            fused.merge(vectorOrder.get(rank), 1.0 / (k + rank + 1), Double::sum);
        }
        for (int rank = 0; rank < lexicalOrder.size(); rank++) {
            fused.merge(lexicalOrder.get(rank), 1.0 / (k + rank + 1), Double::sum);
        }
        return fused;
    }

    private static void flushAscii(StringBuilder run, List<String> tokens) {
        if (run.length() >= 2) {
            tokens.add(run.toString());
        }
        run.setLength(0);
    }

    private static void flushCjk(StringBuilder run, List<String> tokens) {
        if (run.length() == 0) {
            return;
        }
        if (run.length() == 1) {
            // 保留单字核心实词（如“辣”“面”“饭”“茶”“鸡”“牛”）以支持短需求，但仅作补充词元
            tokens.add(run.toString());
        } else {
            for (int i = 0; i < run.length() - 1; i++) {
                tokens.add(run.substring(i, i + 2));
            }
        }
        run.setLength(0);
    }

    private static boolean isCjk(char ch) {
        return ch >= '\u4e00' && ch <= '\u9fff';
    }
}
