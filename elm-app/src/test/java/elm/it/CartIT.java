package elm.it;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.entity.Category;
import elm.entity.Dish;
import elm.entity.Merchant;
import elm.entity.Shop;
import elm.entity.ShoppingCartItem;
import elm.entity.User;
import elm.mapper.ShoppingCartItemMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 购物车集成测试。只放「单独看没问题、拼起来才出问题」的场景：
 * 真实落库的累加、跨用户/跨店铺的隔离、商品状态变更贯穿到购物车。
 */
@DisplayName("购物车集成测试")
class CartIT extends IntegrationTestBase {

    @Autowired
    private ShoppingCartItemMapper cartItemMapper;

    private User alice;
    private User bob;
    private Shop shopA;
    private Shop shopB;
    private Dish dishA;
    private Dish dishB;

    @BeforeEach
    void seed() {
        alice = newUser("13800000001");
        bob = newUser("13800000002");
        Merchant merchant = newMerchant("13900000001");
        shopA = newOpenShop(merchant, "A 店");
        shopB = newOpenShop(merchant, "B 店");
        Category catA = newCategory(shopA);
        Category catB = newCategory(shopB);
        dishA = newDish(shopA, catA, "宫保鸡丁", "9.90", 10);
        dishB = newDish(shopB, catB, "鱼香肉丝", "15.50", 10);
    }

    @Test
    @DisplayName("同一菜品连续加入两次，库中只有一行且数量为 2")
    void addItem_twice_accumulatesOneRow() throws Exception {
        addDish(alice, dishA);
        addDish(alice, dishA);

        List<ShoppingCartItem> rows = cartOf(alice);
        assertEquals(1, rows.size(), "同店同商品应当合并成一行");
        assertEquals(2, rows.get(0).getQuantity());
    }

    @Test
    @DisplayName("用户 A 清空购物车后用户 B 的数据不受影响")
    void clear_doesNotTouchOtherUser() throws Exception {
        addDish(alice, dishA);
        addDish(bob, dishA);

        mockMvc.perform(delete("/api/v1/cart-items").session(sessionOf(alice)))
                .andExpect(status().isNoContent());

        assertEquals(0, cartOf(alice).size());
        assertEquals(1, cartOf(bob).size(), "清空只能清自己的，B 的行必须还在");
    }

    @Test
    @DisplayName("清空指定店铺后另一店铺的行仍保留")
    void clear_byShop_keepsOtherShop() throws Exception {
        addDish(alice, dishA);
        addDish(alice, dishA);
        addDish(alice, dishB);

        mockMvc.perform(delete("/api/v1/cart-items")
                        .param("shopId", String.valueOf(shopA.getId()))
                        .session(sessionOf(alice)))
                .andExpect(status().isNoContent());

        List<ShoppingCartItem> rows = cartOf(alice);
        assertEquals(1, rows.size(), "只清 A 店，B 店的行要留下");
        assertEquals(shopB.getId(), rows.get(0).getShopId());
    }

    @Test
    @DisplayName("菜品被商家下架后，购物车查询该行标记为不可下单")
    void list_marksUnlistedDishUnavailable() throws Exception {
        addDish(alice, dishA);

        dishA.setStatus(0);
        dishMapper.updateById(dishA);

        mockMvc.perform(get("/api/v1/cart-items").session(sessionOf(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].items[0].available").value(false));
    }

    // ---------------- 辅助 ----------------

    private void addDish(User user, Dish dish) throws Exception {
        mockMvc.perform(post("/api/v1/cart-items")
                        .session(sessionOf(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemType\":1,\"productId\":" + dish.getId() + ",\"quantity\":1}"))
                .andExpect(status().isCreated());
    }

    private List<ShoppingCartItem> cartOf(User user) {
        return cartItemMapper.selectList(
                new LambdaQueryWrapper<ShoppingCartItem>().eq(ShoppingCartItem::getUserId, user.getId()));
    }
}
