package elm.agent;

import java.util.List;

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
        throw new UnsupportedOperationException("TODO");
    }
}
