package elm.trade.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import elm.api.client.ShopClient;
import elm.api.dto.ItemPriceSnapshotDTO;
import elm.api.dto.ShopTradeSnapshotDTO;
import elm.common.ItemType;
import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.trade.dto.AddCartItemDTO;
import elm.trade.entity.ShoppingCartItem;
import elm.trade.mapper.ShoppingCartItemMapper;
import elm.trade.service.impl.CartServiceImpl;
import elm.trade.vo.CartItemVO;
import elm.trade.vo.CartShopGroupVO;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 购物车服务单元测试。所有外部依赖均被 mock，不加载 Spring 容器。
 *
 * <p>购物车允许跨店，本类里出现最多的断言就是「条件里有没有带上 shopId」—— 漏了它，A 店的行会被 B 店的加购操作累加，是本模块最容易踩的坑。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("购物车服务 CartService")
class CartServiceImplTest {

    private static final long CURRENT_USER = 1L;
    private static final long OTHER_USER = 999L;
    private static final long SHOP_A = 7L;
    private static final long SHOP_B = 8L;
    private static final long DISH_ID = 100L;
    private static final long SETMEAL_ID = 200L;

    @Mock private ShoppingCartItemMapper cartItemMapper;

    @Mock private ShopClient shopClient;

    @InjectMocks private CartServiceImpl cartService;

    /**
     * LambdaQueryWrapper 解析 ShoppingCartItem::getUserId 这类方法引用时要查 TableInfo， 纯单元测试没有 Spring 与
     * MyBatis 上下文，得手动注册一次，否则构造 wrapper 就会抛异常。
     */
    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ShoppingCartItem.class);
    }

    @BeforeEach
    void login() {
        UserContext.setCurrentUser(new LoginUser(CURRENT_USER, UserRole.CUSTOMER));
    }

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    @Test
    @DisplayName("加购事务使用 READ_COMMITTED 隔离级别，避免空表并发 FOR UPDATE 触发 MySQL 间隙锁死锁")
    void addItemUsesReadCommittedIsolationToPreventGapLockDeadlock() throws Exception {
        var method = CartServiceImpl.class.getMethod("addItem", AddCartItemDTO.class);
        var tx =
                method.getAnnotation(
                        org.springframework.transaction.annotation.Transactional.class);
        assertNotNull(tx);
        assertEquals(
                org.springframework.transaction.annotation.Isolation.READ_COMMITTED,
                tx.isolation(),
                "加购事务应显式使用 READ_COMMITTED 消除 InnoDB 间隙锁死锁");
    }

    // ---------------- 加入购物车 ----------------

    @Test
    @DisplayName("首次加入某商品时新建一行，数量为请求的份数")
    void addItem_createsRowWithQuantity() {
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);
        when(cartItemMapper.selectOne(any())).thenReturn(null);

        cartService.addItem(dishDTO(2));

        ArgumentCaptor<ShoppingCartItem> captor = ArgumentCaptor.forClass(ShoppingCartItem.class);
        verify(cartItemMapper, times(1)).insert(captor.capture());
        verify(cartItemMapper, never()).updateById(any());
        assertEquals(2, captor.getValue().getQuantity());
    }

    @Test
    @DisplayName("未指定份数时默认加一件")
    void addItem_defaultsQuantityToOne() {
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);
        when(cartItemMapper.selectOne(any())).thenReturn(null);

        cartService.addItem(dishDTO());

        ArgumentCaptor<ShoppingCartItem> captor = ArgumentCaptor.forClass(ShoppingCartItem.class);
        verify(cartItemMapper).insert(captor.capture());
        assertEquals(1, captor.getValue().getQuantity());
    }

    @Test
    @DisplayName("重复加入同店同商品时份数累加，不新建行")
    void addItem_addsToExistingRow() {
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);
        when(cartItemMapper.selectOne(any())).thenReturn(cartRow(50L, CURRENT_USER, SHOP_A, 2));

        cartService.addItem(dishDTO(3));

        ArgumentCaptor<ShoppingCartItem> captor = ArgumentCaptor.forClass(ShoppingCartItem.class);
        verify(cartItemMapper, times(1)).updateById(captor.capture());
        verify(cartItemMapper, never()).insert(any());
        assertEquals(5, captor.getValue().getQuantity());
    }

    @Test
    @DisplayName("份数为 0 或负数时拒绝")
    void addItem_rejectsNonPositiveQuantity() {
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);

        assertThrows(ParamException.class, () -> cartService.addItem(dishDTO(0)));
        assertThrows(ParamException.class, () -> cartService.addItem(dishDTO(-1)));
        verify(cartItemMapper, never()).insert(any());
        verify(cartItemMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("菜品按 dishId 查重")
    void addItem_matchesByDishId() {
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);
        when(cartItemMapper.selectOne(any())).thenReturn(null);

        cartService.addItem(dishDTO());

        assertTrue(capturedQuerySql().contains("dish_id"), "菜品查重条件应含 dish_id");
    }

    @Test
    @DisplayName("套餐按 setmealId 查重")
    void addItem_matchesBySetmealId() {
        givenOpenShop(SHOP_A);
        givenOnSaleSetmeal(SETMEAL_ID, SHOP_A);
        when(cartItemMapper.selectOne(any())).thenReturn(null);

        cartService.addItem(setmealDTO());

        assertTrue(capturedQuerySql().contains("setmeal_id"), "套餐查重条件应含 setmeal_id");
    }

    @Test
    @DisplayName("查重条件必须同时含 userId 与 shopId，跨店同名商品不能互相累加")
    void addItem_scopesDedupByShop() {
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);
        when(cartItemMapper.selectOne(any())).thenReturn(null);

        cartService.addItem(dishDTO());

        String sql = capturedQuerySql();
        assertTrue(sql.contains("user_id"), "查重条件应含 user_id");
        assertTrue(sql.contains("shop_id"), "查重条件必须含 shop_id，否则 A 店的行会被 B 店的加购累加");
    }

    @Test
    @DisplayName("店铺归属由商品反查得出，不取自请求体")
    void addItem_derivesShopIdFromDish() {
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);
        when(cartItemMapper.selectOne(any())).thenReturn(null);

        cartService.addItem(dishDTO());

        ArgumentCaptor<ShoppingCartItem> captor = ArgumentCaptor.forClass(ShoppingCartItem.class);
        verify(cartItemMapper).insert(captor.capture());
        assertEquals(SHOP_A, captor.getValue().getShopId());
    }

    @Test
    @DisplayName("用户身份取自登录态，请求体伪造的 userId 不生效")
    void addItem_takesUserIdFromContext() {
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);
        when(cartItemMapper.selectOne(any())).thenReturn(null);

        cartService.addItem(dishDTO());

        ArgumentCaptor<ShoppingCartItem> captor = ArgumentCaptor.forClass(ShoppingCartItem.class);
        verify(cartItemMapper).insert(captor.capture());
        assertEquals(CURRENT_USER, captor.getValue().getUserId());
    }

    @Test
    @DisplayName("购物车允许跨店，车内已有其他店铺商品时照常写入")
    void addItem_allowsCrossShopItems() {
        givenOpenShop(SHOP_B);
        givenOnSaleDish(DISH_ID, SHOP_B, 10);
        when(cartItemMapper.selectOne(any())).thenReturn(null);

        cartService.addItem(dishDTO());

        ArgumentCaptor<ShoppingCartItem> captor = ArgumentCaptor.forClass(ShoppingCartItem.class);
        verify(cartItemMapper, times(1)).insert(captor.capture());
        assertEquals(SHOP_B, captor.getValue().getShopId());
    }

    @Test
    @DisplayName("productId 与 setmealId 同时为空时拒绝，且不发起查询")
    void addItem_rejectsMissingItemId() {
        AddCartItemDTO dto = new AddCartItemDTO();
        dto.setItemType(ItemType.DISH);

        assertThrows(ParamException.class, () -> cartService.addItem(dto));
        verify(cartItemMapper, never()).selectOne(any());
        verify(cartItemMapper, never()).insert(any());
    }

    @Test
    @DisplayName("商品不存在或已删除时返回 404 语义")
    void addItem_rejectsMissingDish() {
        when(shopClient.item(ItemType.DISH, DISH_ID)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> cartService.addItem(dishDTO()));
        verify(cartItemMapper, never()).insert(any());
    }

    @Test
    @DisplayName("商品已下架时不能加入购物车")
    void addItem_rejectsUnlistedDish() {
        givenOpenShop(SHOP_A);
        ItemPriceSnapshotDTO dish = dish(DISH_ID, SHOP_A, 10);
        dish.setStatus(0);
        when(shopClient.item(ItemType.DISH, DISH_ID)).thenReturn(dish);

        assertThrows(BusinessException.class, () -> cartService.addItem(dishDTO()));
        verify(cartItemMapper, never()).insert(any());
    }

    @Test
    @DisplayName("店铺临时闭店时不能加入购物车")
    void addItem_rejectsClosedShop() {
        // 能否下单由 ShopService 统一判定，购物车不自己重写一遍规则
        ShopTradeSnapshotDTO closed = new ShopTradeSnapshotDTO();
        closed.setUnavailableReason("该店铺临时闭店中，不可下单");
        when(shopClient.shop(SHOP_A)).thenReturn(closed);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);

        assertThrows(BusinessException.class, () -> cartService.addItem(dishDTO()));
        verify(cartItemMapper, never()).insert(any());
    }

    @Test
    @DisplayName("加购前调用店铺可用性校验，不自行判定店铺状态")
    void addItem_delegatesShopCheck() {
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);
        when(cartItemMapper.selectOne(any())).thenReturn(null);

        cartService.addItem(dishDTO());

        verify(shopClient).shop(SHOP_A);
    }

    @Test
    @DisplayName("累加后数量超过库存时拒绝加购")
    void addItem_rejectsQuantityOverStock() {
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 3);
        when(cartItemMapper.selectOne(any())).thenReturn(cartRow(50L, CURRENT_USER, SHOP_A, 3));

        assertThrows(BusinessException.class, () -> cartService.addItem(dishDTO()));
        verify(cartItemMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("套餐不校验库存，只看是否上架")
    void addItem_skipsStockCheckForSetmeal() {
        givenOpenShop(SHOP_A);
        givenOnSaleSetmeal(SETMEAL_ID, SHOP_A);
        when(cartItemMapper.selectOne(any())).thenReturn(cartRow(50L, CURRENT_USER, SHOP_A, 99));

        cartService.addItem(setmealDTO());

        verify(cartItemMapper, times(1)).updateById(any());
    }

    @Test
    @DisplayName("累加后数量超过单品上限时拒绝")
    void addItem_rejectsQuantityOverMax() {
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10000);
        when(cartItemMapper.selectOne(any()))
                .thenReturn(cartRow(50L, CURRENT_USER, SHOP_A, CartService.MAX_QUANTITY));

        assertThrows(ParamException.class, () -> cartService.addItem(dishDTO()));
        verify(cartItemMapper, never()).updateById(any());
    }

    // ---------------- 修改数量 ----------------

    @Test
    @DisplayName("修改数量为下限 1 时正常更新")
    void updateQuantity_updatesRow() {
        when(cartItemMapper.selectById(50L)).thenReturn(cartRow(50L, CURRENT_USER, SHOP_A, 5));
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);

        cartService.updateQuantity(50L, 1);

        ArgumentCaptor<ShoppingCartItem> captor = ArgumentCaptor.forClass(ShoppingCartItem.class);
        verify(cartItemMapper, times(1)).updateById(captor.capture());
        assertEquals(1, captor.getValue().getQuantity());
    }

    @Test
    @DisplayName("数量改为 0 等于移除该条目，不写入 0")
    void updateQuantity_removesRowWhenZero() {
        when(cartItemMapper.selectById(50L)).thenReturn(cartRow(50L, CURRENT_USER, SHOP_A, 5));

        cartService.updateQuantity(50L, 0);

        verify(cartItemMapper, times(1)).deleteById(50L);
        verify(cartItemMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("数量为负数时拒绝")
    void updateQuantity_rejectsNegative() {
        when(cartItemMapper.selectById(50L)).thenReturn(cartRow(50L, CURRENT_USER, SHOP_A, 5));

        assertThrows(ParamException.class, () -> cartService.updateQuantity(50L, -1));
        verify(cartItemMapper, never()).updateById(any());
        verify(cartItemMapper, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("数量上越界：等于上限通过，超过拒绝")
    void updateQuantity_rejectsAboveMax() {
        when(cartItemMapper.selectById(50L)).thenReturn(cartRow(50L, CURRENT_USER, SHOP_A, 5));
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10000);

        cartService.updateQuantity(50L, CartService.MAX_QUANTITY);
        verify(cartItemMapper, times(1)).updateById(any());

        assertThrows(
                ParamException.class,
                () -> cartService.updateQuantity(50L, CartService.MAX_QUANTITY + 1));
        verify(cartItemMapper, times(1)).updateById(any());
    }

    @Test
    @DisplayName("条目不存在时返回 404 语义")
    void updateQuantity_rejectsMissingRow() {
        when(cartItemMapper.selectById(50L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> cartService.updateQuantity(50L, 2));
        verify(cartItemMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("不能修改他人购物车的条目")
    void updateQuantity_rejectsOtherUsersRow() {
        when(cartItemMapper.selectById(50L)).thenReturn(cartRow(50L, OTHER_USER, SHOP_A, 5));

        assertThrows(ForbiddenException.class, () -> cartService.updateQuantity(50L, 2));
        verify(cartItemMapper, never()).updateById(any());
    }

    // ---------------- 删除条目 ----------------

    @Test
    @DisplayName("删除自己的条目")
    void removeItem_deletesRow() {
        when(cartItemMapper.selectById(50L)).thenReturn(cartRow(50L, CURRENT_USER, SHOP_A, 5));

        cartService.removeItem(50L);

        verify(cartItemMapper, times(1)).deleteById(50L);
    }

    @Test
    @DisplayName("删除不存在的条目返回 404 语义")
    void removeItem_rejectsMissingRow() {
        when(cartItemMapper.selectById(50L)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> cartService.removeItem(50L));
        verify(cartItemMapper, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("不能删除他人购物车的条目")
    void removeItem_rejectsOtherUsersRow() {
        when(cartItemMapper.selectById(50L)).thenReturn(cartRow(50L, OTHER_USER, SHOP_A, 5));

        assertThrows(ForbiddenException.class, () -> cartService.removeItem(50L));
        verify(cartItemMapper, never()).deleteById(anyLong());
    }

    // ---------------- 查看购物车 ----------------

    @Test
    @DisplayName("购物车为空时返回空列表而不是 null")
    void listGrouped_returnsEmptyListWhenNoRows() {
        when(cartItemMapper.selectList(any())).thenReturn(Collections.emptyList());

        List<CartShopGroupVO> groups = cartService.listGrouped();

        assertNotNull(groups, "空购物车也不能返回 null，前端要能直接遍历");
        assertTrue(groups.isEmpty());
    }

    @Test
    @DisplayName("查询条件含当前用户，且按加入时间升序")
    void listGrouped_ordersByCreatedAt() {
        when(cartItemMapper.selectList(any())).thenReturn(Collections.emptyList());

        cartService.listGrouped();

        String sql = capturedListSql();
        assertTrue(sql.contains("user_id"), "只能查自己的购物车");
        assertTrue(sql.toLowerCase().contains("created_at"), "应按加入时间排序");
    }

    @Test
    @DisplayName("车内含两家店的商品时返回两个分组")
    void listGrouped_groupsByShop() {
        when(cartItemMapper.selectList(any()))
                .thenReturn(
                        Arrays.asList(
                                cartRow(50L, CURRENT_USER, SHOP_A, 1),
                                cartRow(51L, CURRENT_USER, SHOP_B, 2)));
        givenOpenShop(SHOP_A);
        givenOpenShop(SHOP_B);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);

        List<CartShopGroupVO> groups = cartService.listGrouped();

        assertEquals(2, groups.size(), "两家店的商品应分成两组");
    }

    @Test
    @DisplayName("店铺已打烊时该分组标记为不可下单，但接口本身不失败")
    void listGrouped_marksClosedShopNotOrderable() {
        when(cartItemMapper.selectList(any()))
                .thenReturn(Collections.singletonList(cartRow(50L, CURRENT_USER, SHOP_A, 1)));
        when(shopClient.shop(SHOP_A)).thenReturn(shop(SHOP_A));
        // 列表要的是布尔值：一家店打烊不该让整个购物车接口报错
        ShopTradeSnapshotDTO closed = shop(SHOP_A);
        closed.setUnavailableReason("店铺当前不营业");
        when(shopClient.shop(SHOP_A)).thenReturn(closed);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);

        List<CartShopGroupVO> groups = cartService.listGrouped();

        assertFalse(groups.get(0).getOrderable(), "打烊的店铺不能下单，分组上要标出来");
    }

    @Test
    @DisplayName("商品被商家下架后该条目标记为不可下单")
    void listGrouped_marksUnlistedItemUnavailable() {
        when(cartItemMapper.selectList(any()))
                .thenReturn(Collections.singletonList(cartRow(50L, CURRENT_USER, SHOP_A, 1)));
        givenOpenShop(SHOP_A);
        ItemPriceSnapshotDTO unlisted = dish(DISH_ID, SHOP_A, 10);
        unlisted.setStatus(0);
        when(shopClient.item(ItemType.DISH, DISH_ID)).thenReturn(unlisted);

        List<CartShopGroupVO> groups = cartService.listGrouped();

        CartItemVO item = groups.get(0).getItems().get(0);
        assertFalse(item.getAvailable(), "下架商品应标记为不可下单");
    }

    @Test
    @DisplayName("条目单价与小计实时取自商品，不取自购物车表")
    void listGrouped_computesAmountFromLivePrice() {
        when(cartItemMapper.selectList(any()))
                .thenReturn(Collections.singletonList(cartRow(50L, CURRENT_USER, SHOP_A, 3)));
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);

        List<CartShopGroupVO> groups = cartService.listGrouped();

        CartItemVO item = groups.get(0).getItems().get(0);
        assertEquals(0, new BigDecimal("9.90").compareTo(item.getUnitPrice()), "单价应取自商品");
        assertEquals(0, new BigDecimal("29.70").compareTo(item.getAmount()), "小计 = 单价 × 数量，不得截断小数");
    }

    @Test
    @DisplayName("分组小计只累加可下单的条目")
    void listGrouped_totalSkipsUnavailableItems() {
        when(cartItemMapper.selectList(any()))
                .thenReturn(
                        Arrays.asList(
                                cartRow(50L, CURRENT_USER, SHOP_A, 1),
                                setmealRow(51L, CURRENT_USER, SHOP_A, 1)));
        givenOpenShop(SHOP_A);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);
        ItemPriceSnapshotDTO unlisted = setmeal(SETMEAL_ID, SHOP_A);
        unlisted.setStatus(0);
        when(shopClient.item(ItemType.SETMEAL, SETMEAL_ID)).thenReturn(unlisted);

        List<CartShopGroupVO> groups = cartService.listGrouped();

        assertEquals(
                0,
                new BigDecimal("9.90").compareTo(groups.get(0).getTotalAmount()),
                "已下架的套餐不该被计入小计");
    }

    @Test
    @DisplayName("分组带出店铺起送价与配送费，前端据此提示凑单")
    void listGrouped_carriesShopFeeConfig() {
        when(cartItemMapper.selectList(any()))
                .thenReturn(Collections.singletonList(cartRow(50L, CURRENT_USER, SHOP_A, 1)));
        ShopTradeSnapshotDTO shop = shop(SHOP_A);
        shop.setMinOrderAmount(new BigDecimal("20.00"));
        shop.setDeliveryFee(new BigDecimal("3.00"));
        when(shopClient.shop(SHOP_A)).thenReturn(shop);
        givenOnSaleDish(DISH_ID, SHOP_A, 10);

        CartShopGroupVO group = cartService.listGrouped().get(0);

        assertEquals(0, new BigDecimal("20.00").compareTo(group.getMinOrderAmount()));
        assertEquals(0, new BigDecimal("3.00").compareTo(group.getDeliveryFee()));
    }

    // ---------------- 清空与结算取数 ----------------

    @Test
    @DisplayName("不传店铺时清空全车，条件只含 userId")
    void clear_removesAllWhenShopIdNull() {
        cartService.clear(null);

        String sql = capturedDeleteSql();
        assertTrue(sql.contains("user_id"), "清空必须限定当前用户");
        assertFalse(sql.contains("shop_id"), "不传店铺时不应带 shop_id 条件");
    }

    @Test
    @DisplayName("传入店铺时只清该店铺的行")
    void clear_scopesToShopWhenGiven() {
        cartService.clear(SHOP_A);

        String sql = capturedDeleteSql();
        assertTrue(sql.contains("user_id"), "清空必须限定当前用户");
        assertTrue(sql.contains("shop_id"), "按店铺清空必须带 shop_id，否则会把别家店挑好的商品一起清掉");
    }

    @Test
    @DisplayName("下单取数时限定用户与店铺")
    void listByShop_scopesToUserAndShop() {
        when(cartItemMapper.selectList(any())).thenReturn(Collections.emptyList());

        cartService.listByShop(SHOP_A);

        String sql = capturedListSql();
        assertTrue(sql.contains("user_id"));
        assertTrue(sql.contains("shop_id"), "结算只能取该店铺的行");
    }

    // ---------------- 测试夹具 ----------------

    private AddCartItemDTO dishDTO() {
        AddCartItemDTO dto = new AddCartItemDTO();
        dto.setItemType(ItemType.DISH);
        dto.setProductId(DISH_ID);
        return dto;
    }

    private AddCartItemDTO dishDTO(int quantity) {
        AddCartItemDTO dto = dishDTO();
        dto.setQuantity(quantity);
        return dto;
    }

    private AddCartItemDTO setmealDTO() {
        AddCartItemDTO dto = new AddCartItemDTO();
        dto.setItemType(ItemType.SETMEAL);
        dto.setSetmealId(SETMEAL_ID);
        return dto;
    }

    private ShopTradeSnapshotDTO shop(long id) {
        ShopTradeSnapshotDTO shop = new ShopTradeSnapshotDTO();

        shop.setShopName("店铺" + id);

        return shop;
    }

    private void givenOpenShop(long shopId) {
        when(shopClient.shop(shopId)).thenReturn(shop(shopId));
    }

    private ItemPriceSnapshotDTO dish(long id, long shopId, int stock) {
        ItemPriceSnapshotDTO dish = new ItemPriceSnapshotDTO();
        dish.setId(id);
        dish.setShopId(shopId);
        dish.setName("宫保鸡丁");
        dish.setPrice(new BigDecimal("9.90"));
        dish.setStock(stock);
        dish.setStatus(1);
        return dish;
    }

    private void givenOnSaleDish(long id, long shopId, int stock) {
        when(shopClient.item(ItemType.DISH, id)).thenReturn(dish(id, shopId, stock));
    }

    private ItemPriceSnapshotDTO setmeal(long id, long shopId) {
        ItemPriceSnapshotDTO setmeal = new ItemPriceSnapshotDTO();
        setmeal.setId(id);
        setmeal.setShopId(shopId);
        setmeal.setName("双人餐");
        setmeal.setPrice(new BigDecimal("39.00"));
        setmeal.setStatus(1);
        return setmeal;
    }

    private void givenOnSaleSetmeal(long id, long shopId) {
        when(shopClient.item(ItemType.SETMEAL, id)).thenReturn(setmeal(id, shopId));
    }

    private ShoppingCartItem cartRow(long id, long userId, long shopId, int quantity) {
        ShoppingCartItem row = new ShoppingCartItem();
        row.setId(id);
        row.setUserId(userId);
        row.setShopId(shopId);
        row.setItemType(ItemType.DISH);
        row.setDishId(DISH_ID);
        row.setQuantity(quantity);
        row.setCreatedAt(LocalDateTime.now());
        return row;
    }

    private ShoppingCartItem setmealRow(long id, long userId, long shopId, int quantity) {
        ShoppingCartItem row = cartRow(id, userId, shopId, quantity);
        row.setItemType(ItemType.SETMEAL);
        row.setDishId(null);
        row.setSetmealId(SETMEAL_ID);
        return row;
    }

    /** 抓 selectOne 用的 wrapper，断言查重条件 */
    @SuppressWarnings("unchecked")
    private String capturedQuerySql() {
        ArgumentCaptor<LambdaQueryWrapper<ShoppingCartItem>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(cartItemMapper).selectOne(captor.capture());
        return captor.getValue().getTargetSql();
    }

    /** 抓 selectList 用的 wrapper */
    @SuppressWarnings("unchecked")
    private String capturedListSql() {
        ArgumentCaptor<LambdaQueryWrapper<ShoppingCartItem>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(cartItemMapper).selectList(captor.capture());
        return captor.getValue().getTargetSql();
    }

    /** 抓 delete 用的 wrapper */
    @SuppressWarnings("unchecked")
    private String capturedDeleteSql() {
        ArgumentCaptor<LambdaQueryWrapper<ShoppingCartItem>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(cartItemMapper).delete(captor.capture());
        return captor.getValue().getTargetSql();
    }
}
