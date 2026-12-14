package elm.agent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

class SearchMenuToolTest extends ToolFixtures {
    final SearchMenuTool tool = new SearchMenuTool(menu);

    @Test
    void searchesOnlyAffordableAvailableMatchesAtOpenShops() throws Exception {
        when(menu.snapshot(null)).thenReturn(shops());
        var result =
                tool.execute(
                                json(
                                        """
                                        {"keyword":"牛肉","maxPrice":20}
                                        """))
                        .data();
        assertEquals(
                java.util.List.of(11),
                result.findValues("itemId").stream().map(node -> node.intValue()).toList());
    }

    @Test
    void excludesPaidDeliveryClosedAndEmptyShops() throws Exception {
        when(menu.snapshot(null)).thenReturn(shops());
        var result = tool.execute(json("{\"freeDeliveryOnly\":true}")).data();
        assertTrue(result.findValues("shopId").isEmpty());
    }

    @Test
    void scopedMenuPreservesAvailableSetmeals() throws Exception {
        when(menu.snapshot(7L)).thenReturn(shops());
        var data = tool.execute(json("{\"shopId\":7}")).data();
        assertTrue(data.findValuesAsText("name").contains("牛肉套餐"));
        verify(menu).snapshot(7L);
    }

    @Test
    void excludesSpicyItemsWhenCustomerAvoidsChili() throws Exception {
        when(menu.snapshot(null))
                .thenReturn(
                        json(
                                """
                                [{"shopId":7,"open":true,"items":[
                                  {"itemId":1,"name":"香辣鸡饭","price":15,"stock":2,"onSale":true},
                                  {"itemId":2,"name":"清淡鸡饭","price":16,"stock":2,"onSale":true}]}]
                                """));
        var result =
                tool.execute(
                                json(
                                        """
                                        {"keyword":"鸡饭","excludeKeywords":["辣"]}
                                        """))
                        .data();
        assertEquals(java.util.List.of("清淡鸡饭"), result.findValuesAsText("name"));
    }

    @Test
    void exposesEachMatchedItemAsRetrievedContextInRankOrder() throws Exception {
        when(menu.snapshot(7L)).thenReturn(shops());
        var contexts = tool.execute(json("{\"shopId\":7,\"keyword\":\"牛肉\"}")).contexts();

        assertTrue(tool.retrieval());
        assertEquals(
                java.util.List.of("dish:11", "setmeal:14"),
                contexts.stream().map(RetrievedContext::id).toList());
        var dish = contexts.get(0).text();
        assertTrue(dish.contains("轻食"));
        assertTrue(dish.contains("牛肉饭"));
        assertTrue(dish.contains("18"));
    }

    @Test
    void reportsNoContextsWhenNothingMatches() throws Exception {
        when(menu.snapshot(null)).thenReturn(shops());
        var result = tool.execute(json("{\"keyword\":\"寿司\"}"));
        assertTrue(result.contexts().isEmpty());
    }

    @Test
    void reportsSinglePortionMinimumBeforeAddingDeliveryFee() throws Exception {
        when(menu.snapshot(7L)).thenReturn(shops());
        var data =
                tool.execute(
                                json(
                                        """
                                        {"shopId":7,"keyword":"牛肉"}
                                        """))
                        .data();
        var dish = data.at("/0/items/0");
        assertEquals(2, dish.required("shortOfMinimumForOne").asInt());
        assertFalse(dish.has("singlePortionDeliveredPrice"));
        var meal = data.at("/0/items/1");
        assertEquals(0, meal.required("shortOfMinimumForOne").asInt());
        assertEquals(32, meal.required("singlePortionDeliveredPrice").asInt());
    }

    @Test
    void ranksNamesBeforeDescriptionsAndShopNamesWithoutBreakingTies() throws Exception {
        when(menu.snapshot(null))
                .thenReturn(
                        json(
                                """
                                [{"shopId":1,"shopName":"牛肉饭专门店","open":true,"items":[
                                  {"itemId":1,"name":"汤"},
                                  {"itemId":2,"name":"套餐","description":"含牛肉饭"},
                                  {"itemId":3,"name":"大份牛肉饭"},
                                  {"itemId":4,"name":"小份牛肉饭"},
                                  {"itemId":5,"name":"牛肉饭"},
                                  {"itemId":6,"name":"牛肉饭","stock":0}]}]
                                """));
        var result = tool.execute(AgentJson.object().put("keyword", "牛肉饭"));
        assertEquals(
                java.util.List.of("5", "3", "4", "2", "1"),
                result.data().findValuesAsText("itemId"));
        assertEquals(
                java.util.List.of("dish:5", "dish:3", "dish:4", "dish:2", "dish:1"),
                result.contexts().stream().map(RetrievedContext::id).toList());
    }

    @Test
    void appliesBothLimitsAfterRankingAndKeepsCardsInSync() {
        var shops = AgentJson.array();
        for (int i = 1; i <= 13; i++) {
            var items = shops.addObject().put("shopId", i).put("open", true).putArray("items");
            for (int j = 1; j <= 20; j++) {
                items.addObject().put("itemId", i * 100 + j).put("name", "招牌牛肉饭");
            }
            if (i == 13) {
                items.addObject().put("itemId", 1321).put("name", "牛肉饭");
            }
        }
        when(menu.snapshot(null)).thenReturn(shops);
        var result = tool.execute(AgentJson.object().put("keyword", "牛肉饭"));
        assertEquals(12, result.data().size());
        assertEquals(20, result.data().at("/0/items").size());
        assertEquals(1321, result.data().at("/0/items/0/itemId").asInt());
        assertEquals(13, result.cards().get(0).path("shopId").asInt());
        assertEquals(240, result.contexts().size());
        assertEquals("dish:1321", result.contexts().get(0).id());
        assertEquals(1, result.data().at("/1/shopId").asInt());
    }

    @Test
    void doesNotMatchAcrossFieldBoundariesOrFlavorJsonKeys() throws Exception {
        when(menu.snapshot(null))
                .thenReturn(
                        json(
                                """
                                [{"shopName":"牛","open":true,"items":[{"name":"肉饭",
                                  "flavors":[{"name":"口味","value":"清淡"}]}]}]
                                """));
        assertTrue(tool.execute(AgentJson.object().put("keyword", "牛肉")).data().isEmpty());
        assertTrue(tool.execute(AgentJson.object().put("keyword", "value")).data().isEmpty());
        assertEquals(1, tool.execute(AgentJson.object().put("keyword", "清淡")).data().size());
    }

    @Test
    void retrievesCoarseTopCandidatesByVectorSimilarityWithoutThresholdFiltering() throws Exception {
        when(menu.snapshot(null))
                .thenReturn(
                        json(
                                """
                                [{"shopId":1,"shopName":"轻食店","open":true,"minOrderAmount":20,"deliveryFee":3,
                                  "items":[
                                    {"itemType":1,"itemId":101,"name":"炸薯条","description":"油炸小食","price":12,"stock":10,"onSale":true},
                                    {"itemType":1,"itemId":102,"name":"香煎鸡腿饭","description":"鸡腿肉配青菜","price":22,"stock":10,"onSale":true}]}]
                                """));
        EmbeddingPort stub =
                new EmbeddingPort() {
                    @Override
                    public boolean configured() {
                        return true;
                    }

                    @Override
                    public String model() {
                        return "text-embedding-v3";
                    }

                    @Override
                    public int dimensions() {
                        return 2;
                    }

                    @Override
                    public java.util.List<float[]> embed(java.util.List<String> texts) {
                        return texts.stream()
                                .map(
                                        t ->
                                                (t.contains("减脂") || t.contains("鸡腿"))
                                                        ? new float[] {1.0f, 0.0f}
                                                        : new float[] {0.0f, 1.0f})
                                .toList();
                    }
                };

        var ragTool = new SearchMenuTool(menu, stub);
        var result = ragTool.execute(AgentJson.object().put("keyword", "减脂高蛋白"));

        assertEquals(2, result.contexts().size(), "初代最简检索不设最低相似度阈值，返回全部候选并按向量分排序");
        assertEquals("dish:102", result.contexts().get(0).id());
    }
}
