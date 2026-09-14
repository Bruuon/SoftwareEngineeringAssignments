package elm.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.common.BaseContext;
import elm.common.ItemType;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.AddCartItemDTO;
import elm.entity.Dish;
import elm.entity.Setmeal;
import elm.entity.Shop;
import elm.entity.ShoppingCartItem;
import elm.mapper.ShoppingCartItemMapper;
import elm.service.CartService;
import elm.service.DishService;
import elm.service.SetmealService;
import elm.service.ShopService;
import elm.vo.CartItemVO;
import elm.vo.CartShopGroupVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 购物车服务实现。
 *
 * 购物车允许跨店：同一用户可同时持有多家店铺的商品，因此本类里凡是涉及
 * 查重、清空的查询条件都必须同时带上 userId 和 shopId——只带 userId 会让
 * A 店的行被 B 店的操作波及。
 *
 * 商品名称、图片、单价不存在购物车表里，查询时实时取自商品服务，
 * 这样商家改价、下架能立刻反映到用户的购物车。
 */
@Service
public class CartServiceImpl implements CartService {

    @Autowired
    private ShoppingCartItemMapper cartItemMapper;

    @Autowired
    private ShopService shopService;

    @Autowired
    private DishService dishService;

    @Autowired
    private SetmealService setmealService;

    @Override
    public CartItemVO addItem(AddCartItemDTO dto) {
        Long userId = BaseContext.getCurrentId();
        // 商品必须先查出来：店铺归属由商品反查得出，客户端传的 shopId 不作数
        Product product = resolveProduct(dto);
        // 店铺能否下单由 ShopService 统一判定，本模块不重写规则
        shopService.assertShopAvailable(product.shopId);
        requireOnSale(product);

        int added = dto.getQuantity() == null ? 1 : dto.getQuantity();
        if (added <= 0) {
            throw new ParamException("加入份数必须大于 0，实际为 " + added);
        }

        ShoppingCartItem existing = cartItemMapper.selectOne(dedupWrapper(userId, product));
        int quantity = existing == null ? added : existing.getQuantity() + added;
        requireQuantityAllowed(quantity, product);

        if (existing == null) {
            ShoppingCartItem row = new ShoppingCartItem();
            row.setUserId(userId);
            row.setShopId(product.shopId);
            row.setItemType(product.itemType);
            row.setDishId(product.isDish() ? product.id : null);
            row.setSetmealId(product.isDish() ? null : product.id);
            row.setDishFlavor(dto.getDishFlavor());
            row.setQuantity(quantity);
            cartItemMapper.insert(row);
            return toItemVO(row, product);
        }

        existing.setQuantity(quantity);
        cartItemMapper.updateById(existing);
        return toItemVO(existing, product);
    }

    @Override
    public List<CartShopGroupVO> listGrouped() {
        List<ShoppingCartItem> rows = cartItemMapper.selectList(
                new LambdaQueryWrapper<ShoppingCartItem>()
                        .eq(ShoppingCartItem::getUserId, BaseContext.getCurrentId())
                        .orderByAsc(ShoppingCartItem::getCreatedAt));

        // LinkedHashMap 保留店铺首次出现的顺序，前端分块展示的次序才是稳定的
        Map<Long, CartShopGroupVO> groups = new LinkedHashMap<>();
        for (ShoppingCartItem row : rows) {
            CartShopGroupVO group = groups.computeIfAbsent(row.getShopId(), this::newGroup);
            CartItemVO item = toItemVO(row, findProduct(row));
            group.getItems().add(item);
            if (Boolean.TRUE.equals(item.getAvailable())) {
                group.setTotalAmount(group.getTotalAmount().add(item.getAmount()));
            }
        }
        return new ArrayList<>(groups.values());
    }

    @Override
    public void updateQuantity(Long itemId, Integer quantity) {
        ShoppingCartItem row = requireOwnedRow(itemId);
        if (quantity == null || quantity < 0) {
            throw new ParamException("数量不能为负，实际为 " + quantity);
        }
        if (quantity > MAX_QUANTITY) {
            throw new ParamException("单个商品数量不能超过 " + MAX_QUANTITY + "，实际为 " + quantity);
        }
        // DB 约束 chk_cart_items_quantity 要求 quantity > 0，所以减到 0 只能删行，不能写 0
        if (quantity == 0) {
            cartItemMapper.deleteById(itemId);
            return;
        }
        row.setQuantity(quantity);
        cartItemMapper.updateById(row);
    }

    @Override
    public void removeItem(Long itemId) {
        requireOwnedRow(itemId);
        cartItemMapper.deleteById(itemId);
    }

    @Override
    public List<ShoppingCartItem> listByShop(Long shopId) {
        return cartItemMapper.selectList(
                new LambdaQueryWrapper<ShoppingCartItem>()
                        .eq(ShoppingCartItem::getUserId, BaseContext.getCurrentId())
                        .eq(ShoppingCartItem::getShopId, shopId)
                        .orderByAsc(ShoppingCartItem::getCreatedAt));
    }

    @Override
    public void clear(Long shopId) {
        cartItemMapper.delete(
                new LambdaQueryWrapper<ShoppingCartItem>()
                        .eq(ShoppingCartItem::getUserId, BaseContext.getCurrentId())
                        .eq(shopId != null, ShoppingCartItem::getShopId, shopId));
    }

    // ---------------- 校验 ----------------

    /**
     * 查重条件：同一用户、同一店铺、同一商品才算重复。
     * shopId 不可省——跨店购物车里两家店可能各有一个概念相同的商品。
     */
    private LambdaQueryWrapper<ShoppingCartItem> dedupWrapper(Long userId, Product product) {
        return new LambdaQueryWrapper<ShoppingCartItem>()
                .eq(ShoppingCartItem::getUserId, userId)
                .eq(ShoppingCartItem::getShopId, product.shopId)
                .eq(product.isDish(), ShoppingCartItem::getDishId, product.id)
                .eq(!product.isDish(), ShoppingCartItem::getSetmealId, product.id);
    }

    private void requireOnSale(Product product) {
        if (!product.onSale()) {
            throw new BusinessException("「" + product.name + "」已下架");
        }
    }

    private void requireQuantityAllowed(int quantity, Product product) {
        if (quantity > MAX_QUANTITY) {
            throw new ParamException("单个商品数量不能超过 " + MAX_QUANTITY);
        }
        // 套餐表没有库存字段，阶段一套餐不校验库存
        if (product.isDish() && product.stock != null && product.stock < quantity) {
            throw new BusinessException("「" + product.name + "」库存不足，仅剩 " + product.stock + " 份");
        }
    }

    /** 取出条目并校验属主，不存在 404、非本人 403 */
    private ShoppingCartItem requireOwnedRow(Long itemId) {
        ShoppingCartItem row = cartItemMapper.selectById(itemId);
        if (row == null) {
            throw new NotFoundException("购物车条目不存在");
        }
        if (!row.getUserId().equals(BaseContext.getCurrentId())) {
            throw new ForbiddenException("无权操作他人的购物车");
        }
        return row;
    }

    // ---------------- 商品查找与组装 ----------------

    /**
     * 按入参定位商品。dishId 与 setmealId 必须且只能有一个，
     * 商品不存在（含已逻辑删除）按 404 处理。
     */
    private Product resolveProduct(AddCartItemDTO dto) {
        if (dto.getProductId() == null && dto.getSetmealId() == null) {
            throw new ParamException("productId 与 setmealId 必须提供其一");
        }
        if (dto.getProductId() != null && dto.getSetmealId() != null) {
            throw new ParamException("productId 与 setmealId 不能同时提供");
        }
        if (dto.getProductId() != null) {
            return ofDish(dishService.getById(dto.getProductId()));
        }
        return ofSetmeal(setmealService.getById(dto.getSetmealId()));
    }

    /** 按购物车行反查商品，商品可能已被商家删除，返回 null 由调用方标记为不可下单 */
    private Product findProduct(ShoppingCartItem row) {
        if (ItemType.DISH == row.getItemType()) {
            Dish dish = dishService.getById(row.getDishId());
            return dish == null ? null : ofDish(dish);
        }
        Setmeal setmeal = setmealService.getById(row.getSetmealId());
        return setmeal == null ? null : ofSetmeal(setmeal);
    }

    private Product ofDish(Dish dish) {
        if (dish == null) {
            throw new NotFoundException("菜品不存在或已下架");
        }
        Product product = new Product();
        product.itemType = ItemType.DISH;
        product.id = dish.getId();
        product.shopId = dish.getShopId();
        product.name = dish.getName();
        product.image = dish.getImage();
        product.price = dish.getPrice();
        product.stock = dish.getStock();
        product.status = dish.getStatus();
        return product;
    }

    private Product ofSetmeal(Setmeal setmeal) {
        if (setmeal == null) {
            throw new NotFoundException("套餐不存在或已下架");
        }
        Product product = new Product();
        product.itemType = ItemType.SETMEAL;
        product.id = setmeal.getId();
        product.shopId = setmeal.getShopId();
        product.name = setmeal.getName();
        product.image = setmeal.getImage();
        product.price = setmeal.getPrice();
        product.status = setmeal.getStatus();
        return product;
    }

    private CartShopGroupVO newGroup(Long shopId) {
        Shop shop = shopService.getById(shopId);
        CartShopGroupVO group = new CartShopGroupVO();
        group.setShopId(shopId);
        group.setShopName(shop == null ? null : shop.getShopName());
        group.setOrderable(shopService.isAvailable(shopId));
        if (!group.getOrderable()) {
            group.setUnorderableReason("店铺当前不营业");
        }
        group.setMinOrderAmount(shop == null || shop.getMinOrderAmount() == null ? BigDecimal.ZERO : shop.getMinOrderAmount());
        group.setDeliveryFee(shop == null || shop.getDeliveryFee() == null ? BigDecimal.ZERO : shop.getDeliveryFee());
        group.setTotalAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        group.setItems(new ArrayList<>());
        return group;
    }

    private CartItemVO toItemVO(ShoppingCartItem row, Product product) {
        CartItemVO vo = new CartItemVO();
        vo.setId(row.getId());
        vo.setItemType(row.getItemType());
        vo.setProductId(row.getDishId());
        vo.setSetmealId(row.getSetmealId());
        vo.setDishFlavor(row.getDishFlavor());
        vo.setQuantity(row.getQuantity());

        if (product == null) {
            vo.setAvailable(false);
            vo.setUnavailableReason("商品已被商家删除");
            vo.setAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            return vo;
        }

        vo.setItemName(product.name);
        vo.setItemImage(product.image);
        vo.setUnitPrice(product.price);
        // 金额一律 BigDecimal 计算并保留两位，不得中途转 int，否则 9.90×3 会变成 29
        vo.setAmount(product.price
                .multiply(BigDecimal.valueOf(row.getQuantity()))
                .setScale(2, RoundingMode.HALF_UP));

        if (!product.onSale()) {
            vo.setAvailable(false);
            vo.setUnavailableReason("商品已下架");
        } else if (product.isDish() && product.stock != null && product.stock < row.getQuantity()) {
            vo.setAvailable(false);
            vo.setUnavailableReason("库存不足，仅剩 " + product.stock + " 份");
        } else {
            vo.setAvailable(true);
        }
        return vo;
    }

    /**
     * 菜品与套餐的统一视图。两者字段大同小异，抹平差异后
     * 加购、列表、金额计算就不必到处写 if (是菜品) else (是套餐)。
     */
    private static final class Product {
        private int itemType;
        private Long id;
        private Long shopId;
        private String name;
        private String image;
        private BigDecimal price;
        /** 套餐无库存概念，恒为 null */
        private Integer stock;
        private Integer status;

        private boolean isDish() {
            return ItemType.DISH == itemType;
        }

        private boolean onSale() {
            return Integer.valueOf(1).equals(status);
        }
    }
}
