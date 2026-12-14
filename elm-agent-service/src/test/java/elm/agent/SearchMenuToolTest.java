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
    void retrievesFuzzyIntentDishesAcrossShopsByVectorSimilarityAndOrdersContextsGlobally()
            throws Exception {
        when(menu.snapshot(null))
                .thenReturn(
                        json(
                                """
                                [
                                  {"shopId":1,"shopName":"日常简餐","open":true,"minOrderAmount":20,"deliveryFee":3,
                                   "items":[
                                     {"itemType":1,"itemId":101,"name":"炸薯条","description":"香脆油炸小食","price":12,"stock":10,"onSale":true},
                                     {"itemType":1,"itemId":102,"name":"香煎鸡腿饭","description":"鸡腿肉配青菜","price":22,"stock":10,"onSale":true}]},
                                  {"shopId":2,"shopName":"轻食能量站","open":true,"minOrderAmount":15,"deliveryFee":0,
                                   "items":[
                                     {"itemType":1,"itemId":201,"name":"水煮鸡胸沙拉","description":"低卡轻负担","price":24,"stock":10,"onSale":true},
                                     {"itemType":1,"itemId":202,"name":"冰可乐","description":"碳酸饮料","price":5,"stock":10,"onSale":true}]}
                                ]
                                """));

        EmbeddingPort stubEmbedding =
                new EmbeddingPort() {
                    @Override
                    public boolean configured() {
                        return true;
                    }

                    @Override
                    public String model() {
                        return "text-embedding-v4";
                    }

                    @Override
                    public int dimensions() {
                        return 3;
                    }

                    @Override
                    public java.util.List<float[]> embed(java.util.List<String> texts) {
                        return texts.stream()
                                .map(
                                        text -> {
                                            if (text.contains("减脂") || text.contains("高蛋白")) {
                                                return new float[] {1.0f, 0.0f, 0.0f};
                                            }
                                            if (text.contains("水煮鸡胸沙拉")) {
                                                return new float[] {0.95f, 0.31f, 0.0f};
                                            }
                                            if (text.contains("香煎鸡腿饭")) {
                                                return new float[] {0.82f, 0.57f, 0.0f};
                                            }
                                            return new float[] {0.0f, 1.0f, 0.0f};
                                        })
                                .toList();
                    }
                };

        var ragTool = new SearchMenuTool(menu, stubEmbedding);
        var result = ragTool.execute(AgentJson.object().put("keyword", "减脂期想吃高蛋白的"));

        assertEquals(
                java.util.List.of("dish:201", "dish:102"),
                result.contexts().stream().map(RetrievedContext::id).toList(),
                "跨店模糊检索证据应按全局向量余弦相似度降序排列，且过滤掉低于阈值的噪声菜品");
        assertEquals(2, result.cards().get(0).path("shopId").asInt());
        assertEquals(1, result.cards().get(1).path("shopId").asInt());
    }

    @Test
    void cachesMenuItemEmbeddingsAcrossRepeatedSearchesUntilItemContentChanges() throws Exception {
        var snapshot1 =
                json(
                        """
                        [{"shopId":1,"shopName":"川香馆","open":true,"minOrderAmount":20,"deliveryFee":0,
                          "items":[
                            {"itemType":1,"itemId":11,"name":"麻婆豆腐","description":"麻辣鲜香","price":18,"stock":5,"onSale":true},
                            {"itemType":1,"itemId":12,"name":"酸梅汤","description":"冰镇解腻","price":5,"stock":5,"onSale":true}]}]
                        """);
        var snapshot2 =
                json(
                        """
                        [{"shopId":1,"shopName":"川香馆","open":true,"minOrderAmount":20,"deliveryFee":0,
                          "items":[
                            {"itemType":1,"itemId":11,"name":"麻婆豆腐","description":"麻辣鲜香，配东北大米更下饭","price":18,"stock":5,"onSale":true},
                            {"itemType":1,"itemId":12,"name":"酸梅汤","description":"冰镇解腻","price":5,"stock":5,"onSale":true}]}]
                        """);
        when(menu.snapshot(null)).thenReturn(snapshot1, snapshot1, snapshot2);

        var embeddedBatches = new java.util.ArrayList<java.util.List<String>>();
        EmbeddingPort trackingEmbedding =
                new EmbeddingPort() {
                    @Override
                    public boolean configured() {
                        return true;
                    }

                    @Override
                    public String model() {
                        return "text-embedding-v4";
                    }

                    @Override
                    public int dimensions() {
                        return 2;
                    }

                    @Override
                    public java.util.List<float[]> embed(java.util.List<String> texts) {
                        embeddedBatches.add(java.util.List.copyOf(texts));
                        return texts.stream().map(t -> new float[] {0.8f, 0.6f}).toList();
                    }
                };

        var ragTool = new SearchMenuTool(menu, trackingEmbedding);
        ragTool.execute(AgentJson.object().put("keyword", "下饭菜"));
        assertEquals(2, embeddedBatches.size(), "首次搜索应分别向量化 2 道菜单商品与 1 条查询词");

        ragTool.execute(AgentJson.object().put("keyword", "解腻饮料"));
        assertEquals(3, embeddedBatches.size(), "菜单未变时第二次搜索不应重复向量化商品");
        assertEquals(1, embeddedBatches.get(2).size());

        ragTool.execute(AgentJson.object().put("keyword", "麻辣"));
        assertEquals(5, embeddedBatches.size(), "商品描述更新后应仅重新向量化发生变更的那 1 道商品");
        assertEquals(1, embeddedBatches.get(3).size());
    }

    @Test
    void includesSetmealIncludedDishesInContextAndFallsBackToLexicalWhenEmbeddingFails()
            throws Exception {
        when(menu.snapshot(null))
                .thenReturn(
                        json(
                                """
                                [{"shopId":4,"shopName":"川香小馆","shopDescription":"免配送费的川菜馆","open":true,
                                  "minOrderAmount":30,"deliveryFee":0,
                                  "items":[
                                    {"itemType":2,"itemId":900004,"categoryName":"双人套餐","name":"川味双人餐",
                                     "price":68,"description":"回锅肉、麻婆豆腐、两碗米饭","onSale":true,
                                     "dishes":[
                                       {"dishId":17,"dishName":"回锅肉","copies":1},
                                       {"dishId":16,"dishName":"麻婆豆腐","copies":1},
                                       {"dishId":19,"dishName":"米饭","copies":2}]}]}]
                                """));
        EmbeddingPort failing = mock(EmbeddingPort.class);
        when(failing.configured()).thenReturn(true);
        when(failing.embed(anyList()))
                .thenThrow(new elm.common.exception.BusinessException("百炼连接超时"));

        var ragTool = new SearchMenuTool(menu, failing);
        var result = ragTool.execute(AgentJson.object().put("keyword", "回锅肉"));

        assertEquals(1, result.contexts().size());
        assertEquals("setmeal:900004", result.contexts().get(0).id());
        assertTrue(result.contexts().get(0).text().contains("包含菜品：回锅肉×1"));
        assertTrue(result.contexts().get(0).text().contains("双人套餐"));
    }
}
