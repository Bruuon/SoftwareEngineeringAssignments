package elm.trade.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.api.client.ShopClient;
import elm.api.dto.ItemPriceSnapshotDTO;
import elm.api.dto.ShopTradeSnapshotDTO;
import elm.common.ItemType;
import elm.common.UserContext;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.trade.dto.AddCartItemDTO;
import elm.trade.entity.ShoppingCartItem;
import elm.trade.mapper.ShoppingCartItemMapper;
import elm.trade.service.CartService;
import elm.trade.vo.CartItemVO;
import elm.trade.vo.CartShopGroupVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CartServiceImpl implements CartService {

    private static final int ON_SALE = 1;
    private static final BigDecimal ZERO_AMOUNT = BigDecimal.ZERO.setScale(2);
    private final ShoppingCartItemMapper cartItemMapper;
    private final ShopClient shopClient;

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CartItemVO addItem(AddCartItemDTO dto) {
        int type = itemType(dto);
        Long id = type == ItemType.DISH ? dto.getProductId() : dto.getSetmealId();
        ItemPriceSnapshotDTO item = shopClient.item(type, id);
        if (item == null) {
            throw new NotFoundException(type == ItemType.DISH ? "菜品不存在或已下架" : "套餐不存在或已下架");
        }
        Catalog.requireAvailable(shopClient.shop(item.getShopId()));
        if (!Objects.equals(item.getStatus(), ON_SALE)) {
            throw new BusinessException("「" + item.getName() + "」已下架");
        }
        int added = dto.getQuantity() == null ? 1 : dto.getQuantity();
        if (added <= 0) {
            throw new ParamException("加入份数必须大于 0，实际为 " + added);
        }

        Long userId = UserContext.getCurrentId();
        ShoppingCartItem row =
                cartItemMapper.selectOne(
                        new LambdaQueryWrapper<ShoppingCartItem>()
                                .eq(ShoppingCartItem::getUserId, userId)
                                .eq(ShoppingCartItem::getShopId, item.getShopId())
                                .eq(type == ItemType.DISH, ShoppingCartItem::getDishId, id)
                                .eq(type == ItemType.SETMEAL, ShoppingCartItem::getSetmealId, id)
                                .last("FOR UPDATE"));
        long requested = row == null ? added : (long) row.getQuantity() + added;
        if (requested > MAX_QUANTITY) {
            throw new ParamException("单个商品数量不能超过 " + MAX_QUANTITY);
        }
        int quantity = (int) requested;
        if (type == ItemType.DISH && item.getStock() != null && item.getStock() < quantity) {
            throw new BusinessException(
                    "「" + item.getName() + "」库存不足，仅剩 " + item.getStock() + " 份");
        }

        if (row == null) {
            row = new ShoppingCartItem();
            row.setUserId(userId);
            row.setShopId(item.getShopId());
            row.setItemType(type);
            row.setDishId(dto.getProductId());
            row.setSetmealId(dto.getSetmealId());
            row.setDishFlavor(dto.getDishFlavor());
            row.setQuantity(quantity);
            cartItemMapper.insert(row);
        } else {
            row.setQuantity(quantity);
            cartItemMapper.updateById(row);
        }
        return view(row, item);
    }

    private int itemType(AddCartItemDTO dto) {
        if (dto.getProductId() == null && dto.getSetmealId() == null) {
            throw new ParamException("productId 与 setmealId 必须提供其一");
        }
        if (dto.getProductId() != null && dto.getSetmealId() != null) {
            throw new ParamException("productId 与 setmealId 不能同时提供");
        }
        return dto.getProductId() == null ? ItemType.SETMEAL : ItemType.DISH;
    }

    @Override
    public List<CartShopGroupVO> listGrouped() {
        List<ShoppingCartItem> rows =
                cartItemMapper.selectList(
                        new LambdaQueryWrapper<ShoppingCartItem>()
                                .eq(ShoppingCartItem::getUserId, UserContext.getCurrentId())
                                .orderByAsc(ShoppingCartItem::getCreatedAt));
        Map<Long, CartShopGroupVO> groups = new LinkedHashMap<>();
        for (ShoppingCartItem row : rows) {
            CartShopGroupVO group = groups.computeIfAbsent(row.getShopId(), this::group);
            CartItemVO item = view(row, Catalog.findItem(shopClient, row));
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
        return cartItemMapper.selectList(inShop(shopId));
    }

    @Override
    public List<ShoppingCartItem> lockForCheckout(Long shopId) {
        return cartItemMapper.selectList(inShop(shopId).last("FOR UPDATE"));
    }

    private LambdaQueryWrapper<ShoppingCartItem> inShop(Long shopId) {
        return new LambdaQueryWrapper<ShoppingCartItem>()
                .eq(ShoppingCartItem::getUserId, UserContext.getCurrentId())
                .eq(ShoppingCartItem::getShopId, shopId)
                .orderByAsc(ShoppingCartItem::getCreatedAt);
    }

    @Override
    public void clear(Long shopId) {
        cartItemMapper.delete(
                new LambdaQueryWrapper<ShoppingCartItem>()
                        .eq(ShoppingCartItem::getUserId, UserContext.getCurrentId())
                        .eq(shopId != null, ShoppingCartItem::getShopId, shopId));
    }

    private ShoppingCartItem requireOwnedRow(Long id) {
        ShoppingCartItem row = cartItemMapper.selectById(id);
        if (row == null) {
            throw new NotFoundException("购物车条目不存在");
        }
        if (!Objects.equals(row.getUserId(), UserContext.getCurrentId())) {
            throw new ForbiddenException("无权操作他人的购物车");
        }
        return row;
    }

    private CartShopGroupVO group(Long shopId) {
        ShopTradeSnapshotDTO shop = shopClient.shop(shopId);
        CartShopGroupVO group = new CartShopGroupVO();
        group.setShopId(shopId);
        group.setShopName(shop == null ? null : shop.getShopName());
        group.setOrderable(shop != null && shop.getUnavailableReason() == null);
        if (!group.getOrderable()) {
            group.setUnorderableReason("店铺当前不营业");
        }
        group.setMinOrderAmount(
                shop == null || shop.getMinOrderAmount() == null
                        ? BigDecimal.ZERO
                        : shop.getMinOrderAmount());
        group.setDeliveryFee(
                shop == null || shop.getDeliveryFee() == null
                        ? BigDecimal.ZERO
                        : shop.getDeliveryFee());
        group.setTotalAmount(ZERO_AMOUNT);
        group.setItems(new ArrayList<>());
        return group;
    }

    private CartItemVO view(ShoppingCartItem row, ItemPriceSnapshotDTO item) {
        CartItemVO vo = new CartItemVO();
        vo.setId(row.getId());
        vo.setItemType(row.getItemType());
        vo.setProductId(row.getDishId());
        vo.setSetmealId(row.getSetmealId());
        vo.setDishFlavor(row.getDishFlavor());
        vo.setQuantity(row.getQuantity());
        if (item == null) {
            vo.setAvailable(false);
            vo.setUnavailableReason("商品已被商家删除");
            vo.setAmount(ZERO_AMOUNT);
            return vo;
        }
        vo.setItemName(item.getName());
        vo.setItemImage(item.getImage());
        vo.setUnitPrice(item.getPrice());
        vo.setAmount(
                item.getPrice()
                        .multiply(BigDecimal.valueOf(row.getQuantity()))
                        .setScale(2, RoundingMode.HALF_UP));
        if (!Objects.equals(item.getStatus(), ON_SALE)) {
            vo.setUnavailableReason("商品已下架");
        } else if (Objects.equals(ItemType.DISH, row.getItemType())
                && item.getStock() != null
                && item.getStock() < row.getQuantity()) {
            vo.setUnavailableReason("库存不足，仅剩 " + item.getStock() + " 份");
        }
        vo.setAvailable(vo.getUnavailableReason() == null);
        return vo;
    }
}
