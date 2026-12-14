package elm.agent;

import java.util.List;

/**
 * 文本向量化端口，将查询词或知识切片映射为稠密浮点向量。
 */
public interface EmbeddingPort {
    boolean configured();

    String model();

    int dimensions();

    List<float[]> embed(List<String> texts);

    default float[] embedOne(String text) {
        return embed(List.of(text)).get(0);
    }

    static EmbeddingPort disabled() {
        return new EmbeddingPort() {
            @Override
            public boolean configured() {
                return false;
            }

            @Override
            public String model() {
                return "disabled";
            }

            @Override
            public int dimensions() {
                return 0;
            }

            @Override
            public List<float[]> embed(List<String> texts) {
                throw new UnsupportedOperationException("EmbeddingPort is not configured");
            }
        };
    }

    static double cosineSimilarity(float[] left, float[] right) {
        if (left == null || right == null || left.length == 0 || left.length != right.length) {
            return 0.0;
        }
        double dot = 0.0;
        double leftNorm = 0.0;
        double rightNorm = 0.0;
        for (int i = 0; i < left.length; i++) {
            dot += (double) left[i] * right[i];
            leftNorm += (double) left[i] * left[i];
            rightNorm += (double) right[i] * right[i];
        }
        if (leftNorm == 0.0 || rightNorm == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm));
    }
}
