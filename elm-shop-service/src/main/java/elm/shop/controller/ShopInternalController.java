package elm.shop.controller;

import com.fasterxml.jackson.core.type.TypeReference;

import elm.api.client.ShopClient;
import elm.api.dto.ItemPriceSnapshotDTO;
import elm.api.dto.ShopTradeSnapshotDTO;
import elm.common.ItemType;
import elm.common.exception.ParamException;
import elm.shop.domain.ShopAvailability;
import elm.shop.entity.Dish;
import elm.shop.entity.Setmeal;
import elm.shop.entity.Shop;
import elm.shop.service.DishService;
import elm.shop.service.SetmealService;
import elm.shop.service.ShopCatalogCache;
import elm.shop.service.ShopOwnership;
import elm.shop.service.ShopService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ShopInternalController implements ShopClient {
    private static final TypeReference<ShopTradeSnapshotDTO> SHOP_SNAPSHOT_TYPE =
            new TypeReference<>() {};

    private final ShopService shops;
    private final DishService dishes;
    private final SetmealService setmeals;
    private final ShopOwnership ownership;
    private final ShopCatalogCache catalogCache;

    public ShopInternalController(
            ShopService shops, DishService dishes, SetmealService setmeals, ShopOwnership ownership) {
        this(shops, dishes, setmeals, ownership, null);
    }

    @Autowired
    public ShopInternalController(
            ShopService shops,
            DishService dishes,
            SetmealService setmeals,
            ShopOwnership ownership,
            ShopCatalogCache catalogCache) {
        this.shops = shops;
        this.dishes = dishes;
        this.setmeals = setmeals;
        this.ownership = ownership;
        this.catalogCache = catalogCache;
    }

    @Override
    public ShopTradeSnapshotDTO shop(Long id) {
        if (catalogCache == null || id == null) {
            return loadShopSnapshot(id);
        }
        return catalogCache.readDirectory(
                "trade-shop:" + id, SHOP_SNAPSHOT_TYPE, () -> loadShopSnapshot(id));
    }

    private ShopTradeSnapshotDTO loadShopSnapshot(Long id) {
        Shop shop = shops.getById(id);
        return new ShopTradeSnapshotDTO(
                shop.getShopName(),
                shop.getMinOrderAmount(),
                shop.getDeliveryFee(),
                ShopAvailability.unavailableReason(shop),
                shop.getMerchantId());
    }

    @Override
    public ItemPriceSnapshotDTO item(int itemType, Long id) {
        // 已删除的商品返回空快照，交易服务仍须展示包含它的购物车。
        if (itemType == ItemType.DISH) {
            Dish dish = dishes.getById(id);
            if (dish == null) {
                return null;
            }
            return new ItemPriceSnapshotDTO(
                    dish.getId(),
                    dish.getShopId(),
                    dish.getCategoryId(),
                    dish.getName(),
                    dish.getImage(),
                    dish.getPrice(),
                    dish.getStock(),
                    dish.getStatus());
        }
        if (itemType == ItemType.SETMEAL) {
            Setmeal setmeal = setmeals.getById(id);
            if (setmeal == null) {
                return null;
            }
            return new ItemPriceSnapshotDTO(
                    setmeal.getId(),
                    setmeal.getShopId(),
                    setmeal.getCategoryId(),
                    setmeal.getName(),
                    setmeal.getImage(),
                    setmeal.getPrice(),
                    null,
                    setmeal.getStatus());
        }
        throw new ParamException("商品类型无效");
    }

    @Override
    public boolean ownsShop(Long merchantId, Long shopId) {
        return ownership.ownsShop(merchantId, shopId);
    }

    @Override
    public void assertOwnedBy(Long shopId, Long merchantId) {
        shops.assertOwnedBy(shopId, merchantId);
    }

    @Override
    public void deductStock(Long dishId, int quantity) {
        dishes.deductStock(dishId, quantity);
    }

    @Override
    public void restoreStock(Long dishId, int quantity) {
        dishes.restoreStock(dishId, quantity);
    }
}
