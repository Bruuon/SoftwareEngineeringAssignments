package elm.agent;

import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.api.client.AgentCartClient;
import elm.api.client.AgentCouponsClient;
import elm.api.client.AgentMenuClient;

abstract class ToolFixtures {
    final AgentMenuClient menu = mock(AgentMenuClient.class);
    final AgentCouponsClient coupons = mock(AgentCouponsClient.class);
    final AgentCartClient cart = mock(AgentCartClient.class);

    JsonNode json(String value) throws Exception {
        return new ObjectMapper().readTree(value);
    }

    JsonNode shops() throws Exception {
        return json(
                """
                [
                  {"shopId":7,"shopName":"轻食","open":true,"minOrderAmount":20,"deliveryFee":3,
                   "items":[
                     {"itemType":1,"itemId":11,"name":"牛肉饭","price":18,"stock":5,"onSale":true},
                     {"itemType":1,"itemId":12,"name":"茶蛋","price":2,"stock":8,"onSale":true},
                     {"itemType":1,"itemId":13,"name":"辣牛肉","price":19,"stock":0,"onSale":true},
                     {"itemType":2,"itemId":14,"name":"牛肉套餐","price":29,"onSale":true}]},
                  {"shopId":8,"open":false,"deliveryFee":0,"items":[{"itemId":15,"name":"牛肉"}]},
                  {"shopId":9,"open":true,"deliveryFee":0,"items":[]}
                ]
                """);
    }

    JsonNode order(int quantity) throws Exception {
        return json(
                        """
                        {"shopId":7,"items":[{"itemType":1,"itemId":11,"quantity":%d}]}
                        """
                        .formatted(quantity));
    }
}
