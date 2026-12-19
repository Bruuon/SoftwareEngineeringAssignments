package elm.agent;

import java.util.List;

/** 文本重排序模型端口，对初筛召回的候选文档按与问题的精细相关性重新打分排序。 */
public interface RerankPort {

    record RankedDocument(int index, double score) {}

    boolean configured();

    String model();

    /**
     * 对候选文档按与 {@code query} 的相关性从高到低重排序，最多返回前 {@code topN} 条。
     *
     * @param query 用户查询词或自然语言问题
     * @param documents 待重排序的候选文本列表
     * @param topN 最多返回的条数
     * @return 按相关性分数降序排列的下标与分数列表
     */
    List<RankedDocument> rerank(String query, List<String> documents, int topN);

    static RerankPort disabled() {
        return new RerankPort() {
            @Override
            public boolean configured() {
                return false;
            }

            @Override
            public String model() {
                return "disabled";
            }

            @Override
            public List<RankedDocument> rerank(String query, List<String> documents, int topN) {
                throw new IllegalStateException("重排序模型未配置");
            }
        };
    }
}
